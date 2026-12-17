package com.example.leaderboard

import androidx.datastore.preferences.core.Preferences
import com.example.data.PreferencesManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class LeaderboardRepository(
    private val api: LeaderboardApi,
    private val preferencesManager: PreferencesManager,
    moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
) {
    private val snapshotAdapter = moshi.adapter(LeaderboardSnapshot::class.java)
    private val highlightsAdapter = moshi.adapter(HomeHighlights::class.java)
    private val lastWeekWinnersAdapter = moshi.adapter(LastWeekWinners::class.java)

    private val cacheMutex = Mutex()
    private val autoSignOutMutex = Mutex()
    private val top5Cache = mutableMapOf<LeaderboardBoard, LeaderboardSnapshot>()
    private val full50Cache = mutableMapOf<LeaderboardBoard, LeaderboardSnapshot>()
    private var homeHighlightsCache: HomeHighlights? = null
    private var lastWeekWinnersCache: LastWeekWinners? = null

    companion object {
        private const val FULL_50_CACHE_MS = 60_000L
        private const val HOME_CACHE_MS = 5 * 60_000L
        const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
        private val NICKNAME_REGEX = Regex("^[A-Za-z0-9 _]+$")

        fun validateNickname(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.length !in 2..16) {
                return "Name must be 2 to 16 characters."
            }
            if (!NICKNAME_REGEX.matches(trimmed)) {
                return "Use only letters, numbers, spaces, or underscores."
            }
            return null
        }

        fun isDefaultPlaceholderName(name: String): Boolean {
            val t = name.trim()
            return t.isBlank() ||
                t.equals("Scroly", ignoreCase = true) ||
                t.equals("Scroly User", ignoreCase = true) ||
                t.equals("You", ignoreCase = true)
        }

        fun isInactiveOverThirtyDays(
            lastActivityMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            return lastActivityMs > 0L && (nowMs - lastActivityMs) > THIRTY_DAYS_MS
        }

        fun isServerProfileSignedOut(
            profile: MyLeaderboardProfileResponse,
            localLeaderboardEnabled: Boolean
        ): Boolean {
            if (!profile.exists) return true
            if (profile.displayName.isNullOrBlank()) return true
            return !profile.leaderboardEnabled && localLeaderboardEnabled
        }
    }

    suspend fun joinLeaderboard(
        rawNickname: String,
        syncManager: LeaderboardSyncManager? = null
    ): ApiResult<String> {
        val nowSec = System.currentTimeMillis() / 1000L
        val blockedUntil = preferencesManager.leaderboardRejoinBlockedUntilEpochSecFlow.first()
        if (blockedUntil > nowSec) {
            return ApiResult.Error(
                code = ApiErrorCode.REJOIN_BLOCKED,
                message = "Wait for next week's battle 🕒",
                blockedUntilEpochSec = blockedUntil
            )
        }

        val trimmed = rawNickname.trim()
        validateNickname(trimmed)?.let { err ->
            return ApiResult.Error(ApiErrorCode.INVALID_NAME, err)
        }
        if (!SupabaseConfig.isConfigured) {
            return ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Supabase keys are not configured yet.")
        }

        when (val sessionRes = api.ensureSession()) {
            is ApiResult.Error -> return sessionRes
            is ApiResult.Success -> Unit
        }

        return when (val nameRes = api.setDisplayName(trimmed)) {
            is ApiResult.Success -> {
                preferencesManager.setUserName(trimmed)
                preferencesManager.setLeaderboardJoined(true)
                preferencesManager.setLeaderboardEnabled(true)
                preferencesManager.setShowInactiveSignoutCard(false)
                preferencesManager.setLeaderboardRejoinBlockedUntilEpochSec(0L)
                preferencesManager.setLastLeaderboardActivityMs(System.currentTimeMillis())
                syncManager?.markDirtyAndUploadNow()
                ApiResult.Success(trimmed)
            }
            is ApiResult.Error -> {
                if (nameRes.code == ApiErrorCode.REJOIN_BLOCKED) {
                    val effectiveUntil = nameRes.blockedUntilEpochSec ?: nextMondayMidnightIstEpochSec()
                    preferencesManager.setLeaderboardRejoinBlockedUntilEpochSec(effectiveUntil)
                }
                nameRes
            }
        }
    }

    suspend fun changeDisplayName(rawNickname: String): ApiResult<String> {
        val trimmed = rawNickname.trim()
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()

        if (!isJoined || !SupabaseConfig.isConfigured) {
            if (trimmed.isNotBlank()) {
                preferencesManager.setUserName(trimmed)
            }
            return ApiResult.Success(trimmed)
        }

        validateNickname(trimmed)?.let { err ->
            return ApiResult.Error(ApiErrorCode.INVALID_NAME, err)
        }

        val currentName = preferencesManager.userNameFlow.first().trim()
        if (currentName == trimmed) {
            return ApiResult.Success(trimmed)
        }

        return when (val res = api.setDisplayName(trimmed)) {
            is ApiResult.Success -> {
                preferencesManager.setUserName(trimmed)
                invalidateInMemoryCaches()
                ApiResult.Success(trimmed)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun setLeaderboardVisibility(enabled: Boolean): ApiResult<Boolean> {
        preferencesManager.setLeaderboardEnabled(enabled)
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (!isJoined || !SupabaseConfig.isConfigured) {
            return ApiResult.Success(enabled)
        }
        return when (val res = api.setLeaderboardEnabled(enabled)) {
            is ApiResult.Success -> {
                invalidateInMemoryCaches()
                ApiResult.Success(enabled)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun deleteMyLeaderboardData(syncManager: LeaderboardSyncManager? = null): ApiResult<Unit> {
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        var blockedUntilSec: Long? = null
        if (isJoined && SupabaseConfig.isConfigured) {
            when (val res = api.deleteMyData()) {
                is ApiResult.Error -> {
                    if (res.code != ApiErrorCode.NOT_CONFIGURED && res.code != ApiErrorCode.UNAUTHORIZED) {
                        return res
                    }
                }
                is ApiResult.Success -> {
                    blockedUntilSec = res.data ?: nextMondayMidnightIstEpochSec()
                }
            }
        }
        syncManager?.resetState()
        preferencesManager.clearAllLeaderboardData()
        if (blockedUntilSec != null) {
            preferencesManager.setLeaderboardRejoinBlockedUntilEpochSec(blockedUntilSec)
        }
        invalidateInMemoryCaches()
        return ApiResult.Success(Unit)
    }

    suspend fun checkInactivityAndAutoSignOut(recordActivityIfActive: Boolean = true): Boolean =
        autoSignOutMutex.withLock {
            val isJoined = preferencesManager.leaderboardJoinedFlow.first()
            if (!isJoined) return@withLock false

            val nowMs = System.currentTimeMillis()
            val lastActivityMs = preferencesManager.getLastLeaderboardActivityMs()
            if (isInactiveOverThirtyDays(lastActivityMs, nowMs)) {
                signOutLocallyForInactivity()
                return@withLock true
            }

            if (SupabaseConfig.isConfigured) {
                val localEnabled = preferencesManager.leaderboardEnabledFlow.first()
                when (val profileRes = api.getMyLeaderboardProfile()) {
                    is ApiResult.Success -> {
                        if (isServerProfileSignedOut(profileRes.data, localEnabled)) {
                            signOutLocallyForInactivity()
                            return@withLock true
                        }
                    }
                    is ApiResult.Error -> Unit
                }
            }

            if (recordActivityIfActive) {
                preferencesManager.setLastLeaderboardActivityMs(nowMs)
            }
            false
        }

    private suspend fun signOutLocallyForInactivity() {
        preferencesManager.clearLeaderboardSessionForAutoSignOut()
        invalidateInMemoryCaches()
    }

    suspend fun getCachedTop5(board: LeaderboardBoard): LeaderboardSnapshot? {
        cacheMutex.withLock {
            top5Cache[board]?.let { return it }
        }
        val key = top5CacheKey(board)
        val loaded = readSnapshotFromDisk(key) ?: return null
        cacheMutex.withLock {
            top5Cache[board] = loaded
        }
        return loaded
    }

    suspend fun fetchTop5(board: LeaderboardBoard): Pair<LeaderboardSnapshot?, ApiResult<LeaderboardSnapshot>> {
        val cached = getCachedTop5(board)
        if (!SupabaseConfig.isConfigured) {
            return cached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard backend not configured.")
        }

        return when (val res = api.getLeaderboard(board, 5)) {
            is ApiResult.Success -> {
                val snapshot = LeaderboardSnapshot(
                    board = board.rpcValue,
                    rows = res.data,
                    fetchedAtMs = System.currentTimeMillis()
                )
                cacheMutex.withLock { top5Cache[board] = snapshot }
                writeSnapshotToDisk(top5CacheKey(board), snapshot)
                snapshot to ApiResult.Success(snapshot)
            }
            is ApiResult.Error -> cached to res
        }
    }

    suspend fun fetchFull50(
        board: LeaderboardBoard,
        forceRefresh: Boolean = false
    ): Pair<LeaderboardSnapshot?, ApiResult<LeaderboardSnapshot>> {
        val now = System.currentTimeMillis()
        val cachedMemory = cacheMutex.withLock { full50Cache[board] }
        if (!forceRefresh && cachedMemory != null && now - cachedMemory.fetchedAtMs < FULL_50_CACHE_MS) {
            return cachedMemory to ApiResult.Success(cachedMemory)
        }

        val diskCached = cachedMemory ?: readSnapshotFromDisk(full50CacheKey(board))
        if (!SupabaseConfig.isConfigured) {
            return diskCached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Leaderboard backend not configured.")
        }

        return when (val res = api.getLeaderboard(board, 50)) {
            is ApiResult.Success -> {
                val snapshot = LeaderboardSnapshot(
                    board = board.rpcValue,
                    rows = res.data,
                    fetchedAtMs = System.currentTimeMillis()
                )
                cacheMutex.withLock { full50Cache[board] = snapshot }
                writeSnapshotToDisk(full50CacheKey(board), snapshot)
                snapshot to ApiResult.Success(snapshot)
            }
            is ApiResult.Error -> diskCached to res
        }
    }

    suspend fun getCachedHomeHighlights(): HomeHighlights? {
        cacheMutex.withLock {
            homeHighlightsCache?.let { return it }
        }
        val raw = preferencesManager.getCachedJson(PreferencesManager.CACHE_HOME_HIGHLIGHTS) ?: return null
        val parsed = try {
            highlightsAdapter.fromJson(raw)
        } catch (_: Exception) {
            null
        } ?: return null
        cacheMutex.withLock {
            homeHighlightsCache = parsed
        }
        return parsed
    }

    suspend fun fetchHomeHighlights(forceRefresh: Boolean = false): Pair<HomeHighlights?, ApiResult<HomeHighlights>> {
        val cached = getCachedHomeHighlights()
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && now - cached.fetchedAtMs < HOME_CACHE_MS) {
            return cached to ApiResult.Success(cached)
        }

        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (!isJoined || !SupabaseConfig.isConfigured) {
            return cached to ApiResult.Error(ApiErrorCode.NOT_CONFIGURED, "Join the weekly leaderboard")
        }

        val doomRes = api.getLeaderboard(LeaderboardBoard.DOOMSCROLLER, 5)
        val champRes = api.getLeaderboard(LeaderboardBoard.CHAMPION, 5)

        if (doomRes is ApiResult.Error && champRes is ApiResult.Error) {
            return cached to doomRes
        }

        val topDoom = (doomRes as? ApiResult.Success)?.data?.firstOrNull() ?: cached?.topDoomscroller
        val topChamp = (champRes as? ApiResult.Success)?.data?.firstOrNull() ?: cached?.topChampion

        val updated = HomeHighlights(
            topDoomscroller = topDoom,
            topChampion = topChamp,
            fetchedAtMs = System.currentTimeMillis()
        )
        cacheMutex.withLock { homeHighlightsCache = updated }
        try {
            preferencesManager.saveCachedJson(
                PreferencesManager.CACHE_HOME_HIGHLIGHTS,
                highlightsAdapter.toJson(updated)
            )
        } catch (_: Exception) {
        }
        return updated to ApiResult.Success(updated)
    }

    suspend fun getCachedLastWeekWinners(): LastWeekWinners? {
        cacheMutex.withLock {
            lastWeekWinnersCache?.let { return it }
        }
        val raw = preferencesManager.getCachedJson(PreferencesManager.CACHE_LAST_WEEK_WINNERS) ?: return null
        val parsed = try {
            lastWeekWinnersAdapter.fromJson(raw)
        } catch (_: Exception) {
            null
        } ?: return null
        cacheMutex.withLock {
            lastWeekWinnersCache = parsed
        }
        return parsed
    }

    suspend fun fetchLastWeekWinners(): LastWeekWinners? {
        val isJoined = preferencesManager.leaderboardJoinedFlow.first()
        if (!isJoined || !SupabaseConfig.isConfigured) {
            return null
        }

        val expectedWeekStart = computeLastWeekStartIst()
        val cached = getCachedLastWeekWinners()
        if (cached != null && cached.weekStart == expectedWeekStart) {
            return cached
        }

        return when (val res = api.getWeekWinners(weeksAgo = 1)) {
            is ApiResult.Success -> {
                val champ = res.data.firstOrNull { it.board.equals("champion", ignoreCase = true) }
                val doom = res.data.firstOrNull { it.board.equals("doomscroller", ignoreCase = true) }
                val resolvedWeekStart = res.data.firstOrNull()?.weekStart?.takeIf { it.isNotBlank() }
                    ?: expectedWeekStart
                val updated = LastWeekWinners(
                    weekStart = resolvedWeekStart,
                    champion = champ,
                    doomscroller = doom,
                    fetchedAtMs = System.currentTimeMillis()
                )
                cacheMutex.withLock { lastWeekWinnersCache = updated }
                try {
                    preferencesManager.saveCachedJson(
                        PreferencesManager.CACHE_LAST_WEEK_WINNERS,
                        lastWeekWinnersAdapter.toJson(updated)
                    )
                } catch (_: Exception) {
                }
                updated
            }
            is ApiResult.Error -> cached?.takeIf { it.weekStart == expectedWeekStart }
        }
    }

    suspend fun submitCount(
        total: Int,
        instagram: Int,
        youtube: Int,
        facebook: Int,
        trackingActive: Boolean
    ): ApiResult<SubmitCountStatus> {
        return api.submitTodayCount(
            total = total,
            instagram = instagram,
            youtube = youtube,
            facebook = facebook,
            trackingActive = trackingActive
        )
    }

    private suspend fun invalidateInMemoryCaches() {
        cacheMutex.withLock {
            top5Cache.clear()
            full50Cache.clear()
            homeHighlightsCache = null
            lastWeekWinnersCache = null
        }
    }

    private fun computeLastWeekStartIst(): String {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
                add(Calendar.DAY_OF_MONTH, -1)
            }
            add(Calendar.DAY_OF_MONTH, -7)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        return sdf.format(cal.time)
    }

    private fun nextMondayMidnightIstEpochSec(): Long {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val nextMonday = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            do {
                add(Calendar.DAY_OF_MONTH, 1)
            } while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY)
        }
        return nextMonday.timeInMillis / 1000L
    }

    private fun top5CacheKey(board: LeaderboardBoard): Preferences.Key<String> = when (board) {
        LeaderboardBoard.CHAMPION -> PreferencesManager.CACHE_CHAMPION_TOP5
        LeaderboardBoard.DOOMSCROLLER -> PreferencesManager.CACHE_DOOMSCROLLER_TOP5
    }

    private fun full50CacheKey(board: LeaderboardBoard): Preferences.Key<String> = when (board) {
        LeaderboardBoard.CHAMPION -> PreferencesManager.CACHE_CHAMPION_FULL50
        LeaderboardBoard.DOOMSCROLLER -> PreferencesManager.CACHE_DOOMSCROLLER_FULL50
    }

    private suspend fun readSnapshotFromDisk(key: Preferences.Key<String>): LeaderboardSnapshot? {
        val raw = preferencesManager.getCachedJson(key) ?: return null
        return try {
            snapshotAdapter.fromJson(raw)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun writeSnapshotToDisk(key: Preferences.Key<String>, snapshot: LeaderboardSnapshot) {
        try {
            preferencesManager.saveCachedJson(key, snapshotAdapter.toJson(snapshot))
        } catch (_: Exception) {
        }
    }
}
