package com.example.leaderboard

import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.data.DailyScroll
import com.example.data.PreferencesManager
import com.example.data.ScrollRepository
import com.example.service.ScrollAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.min

class LeaderboardSyncManager(
    private val leaderboardRepository: LeaderboardRepository,
    private val scrollRepository: ScrollRepository,
    private val preferencesManager: PreferencesManager,
    private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val uploadMutex = Mutex()

    @Volatile
    private var isDirty: Boolean = false

    @Volatile
    private var firstDirtyAtMs: Long = 0L

    @Volatile
    private var lastUploadAttemptAtMs: Long = 0L

    @Volatile
    private var consecutiveFailures: Int = 0

    @Volatile
    private var nextRetryAllowedAtMs: Long = 0L

    private var observerStarted = false
    private var idleUploadJob: Job? = null
    private var continuousUploadJob: Job? = null

    companion object {
        private const val IDLE_DELAY_MS = 30_000L
        private const val CONTINUOUS_CAP_MS = 5 * 60_000L
        private const val BASE_BACKOFF_MS = 30_000L
        private const val MAX_BACKOFF_MS = 15 * 60_000L
    }

    fun startObserving() {
        if (observerStarted) return
        observerStarted = true
        scope.launch {
            var previous: DailyScroll? = null
            scrollRepository.getTodayScrollFlow()
                .distinctUntilChanged { a, b ->
                    a.date == b.date &&
                        a.total == b.total &&
                        a.instagram == b.instagram &&
                        a.youtube == b.youtube &&
                        a.facebook == b.facebook
                }
                .collect { current ->
                    val prev = previous
                    previous = current
                    if (prev != null && (current.date != prev.date || current.total > prev.total)) {
                        onReelIncrementDetected()
                    }
                }
        }
    }

    fun onAppOrServiceStarted() {
        scope.launch {
            sendDailyHeartbeatIfNeeded()
            if (isDirty) {
                uploadIfNeeded(ignoreBackoff = false)
            }
        }
    }

    fun markDirtyAndUploadNow() {
        isDirty = true
        if (firstDirtyAtMs == 0L) {
            firstDirtyAtMs = System.currentTimeMillis()
        }
        scope.launch {
            uploadIfNeeded(ignoreBackoff = true)
        }
    }

    suspend fun syncBeforeLeaderboardOpen() {
        if (isDirty) {
            uploadIfNeeded(ignoreBackoff = true)
        } else {
            sendDailyHeartbeatIfNeeded()
        }
    }

    fun resetState() {
        idleUploadJob?.cancel()
        continuousUploadJob?.cancel()
        isDirty = false
        firstDirtyAtMs = 0L
        lastUploadAttemptAtMs = 0L
        consecutiveFailures = 0
        nextRetryAllowedAtMs = 0L
    }

    private suspend fun onReelIncrementDetected() {
        if (!isUploadEligible()) return

        val now = System.currentTimeMillis()
        isDirty = true
        if (firstDirtyAtMs == 0L) {
            firstDirtyAtMs = now
        }

        // Trigger (1): 30s idle after the latest reel increment
        idleUploadJob?.cancel()
        idleUploadJob = scope.launch {
            delay(IDLE_DELAY_MS)
            uploadIfNeeded(ignoreBackoff = false)
        }

        // Trigger (2): Upload after 5 minutes of continuous scrolling
        val lastUploadAt = preferencesManager.lastLeaderboardUploadAtFlow.first().coerceAtLeast(firstDirtyAtMs)
        if (now - lastUploadAt >= CONTINUOUS_CAP_MS) {
            uploadIfNeeded(ignoreBackoff = false)
        } else if (continuousUploadJob == null || continuousUploadJob?.isActive != true) {
            val remaining = (CONTINUOUS_CAP_MS - (now - lastUploadAt)).coerceAtLeast(1_000L)
            continuousUploadJob = scope.launch {
                delay(remaining)
                if (isDirty) {
                    uploadIfNeeded(ignoreBackoff = false)
                }
            }
        }
    }

    private suspend fun sendDailyHeartbeatIfNeeded() {
        if (!isUploadEligible()) return
        val todayIst = currentIstDateString()
        val lastHeartbeatDay = preferencesManager.lastHeartbeatDayFlow.first()
        if (lastHeartbeatDay == todayIst) return

        val todayScroll = scrollRepository.getTodayScrollFlow().first()
        val trackingActive = isAccessibilityEnabled(context)
        val result = uploadMutex.withLock {
            leaderboardRepository.submitCount(
                total = todayScroll.total,
                instagram = todayScroll.instagram,
                youtube = todayScroll.youtube,
                facebook = todayScroll.facebook,
                trackingActive = trackingActive
            )
        }

        if (result is ApiResult.Success) {
            preferencesManager.setLastHeartbeatDay(todayIst)
            preferencesManager.setLastLeaderboardUploadAt(System.currentTimeMillis())
            isDirty = false
            firstDirtyAtMs = 0L
            consecutiveFailures = 0
            nextRetryAllowedAtMs = 0L
        }
    }

    private suspend fun uploadIfNeeded(ignoreBackoff: Boolean) {
        if (!isDirty) return
        if (!isUploadEligible()) return

        val now = System.currentTimeMillis()
        if (!ignoreBackoff && now < nextRetryAllowedAtMs) {
            return
        }

        uploadMutex.withLock {
            if (!isDirty) return
            lastUploadAttemptAtMs = System.currentTimeMillis()
            val todayScroll = scrollRepository.getTodayScrollFlow().first()
            val trackingActive = isAccessibilityEnabled(context)

            val result = leaderboardRepository.submitCount(
                total = todayScroll.total,
                instagram = todayScroll.instagram,
                youtube = todayScroll.youtube,
                facebook = todayScroll.facebook,
                trackingActive = trackingActive
            )

            when (result) {
                is ApiResult.Success -> {
                    val finishedAt = System.currentTimeMillis()
                    isDirty = false
                    firstDirtyAtMs = 0L
                    consecutiveFailures = 0
                    nextRetryAllowedAtMs = 0L
                    continuousUploadJob?.cancel()
                    preferencesManager.setLastLeaderboardUploadAt(finishedAt)
                    preferencesManager.setLastHeartbeatDay(currentIstDateString())
                }
                is ApiResult.Error -> {
                    consecutiveFailures += 1
                    val exponent = (consecutiveFailures - 1).coerceIn(0, 5)
                    val backoffMs = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * (1L shl exponent))
                    nextRetryAllowedAtMs = System.currentTimeMillis() + backoffMs
                    // Keep isDirty = true so the next trigger retries after backoff
                }
            }
        }
    }

    private suspend fun isUploadEligible(): Boolean {
        if (!SupabaseConfig.isConfigured) return false
        val joined = preferencesManager.leaderboardJoinedFlow.first()
        val enabled = preferencesManager.leaderboardEnabledFlow.first()
        return joined && enabled
    }

    private fun currentIstDateString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        return sdf.format(Date())
    }

    private fun isAccessibilityEnabled(ctx: Context): Boolean {
        return try {
            val expectedComponent = "${ctx.packageName}/${ScrollAccessibilityService::class.java.name}"
            val enabledServices = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = splitter.next()
                if (component.equals(expectedComponent, ignoreCase = true)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
