package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.ScrollApplication
import com.example.utils.AdLabels
import com.example.utils.DebugLogManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Centralized Instagram Reels detection & timing configuration.
 *
 * IMPORTANT: Do NOT guess Instagram view IDs.
 * After capturing a TreeDump log from Logcat (tag: "TreeDump") while Instagram Reels is open,
 * fill in the exact `viewIdResourceName` values and fine-tune the screen-fraction bounds below.
 */
object InstagramReelsConfig {
    const val PACKAGE_NAME = "com.instagram.android"

    // =========================================================================
    // 1. INSTAGRAM VIEW IDs — CALIBRATED FROM REAL TreeDump
    // =========================================================================

    const val REELS_PAGER_ID = "com.instagram.android:id/clips_viewer_view_pager"
    const val COMMENT_THREAD_EDITTEXT_ID = "com.instagram.android:id/layout_comment_thread_edittext"
    const val USERNAME_VIEW_ID = "com.instagram.android:id/clips_author_username"
    const val PROFILE_ICON_VIEW_ID = "com.instagram.android:id/clips_author_profile_pic"
    const val CAPTION_VIEW_ID = "com.instagram.android:id/clips_caption_component"
    const val AUDIO_VIEW_ID = "" // No audio view exists in dump; audio removed from ReelIdentity
    const val LIKE_BUTTON_VIEW_ID = "com.instagram.android:id/like_button"
    const val COMMENT_BUTTON_VIEW_ID = "com.instagram.android:id/comment_button"
    const val SHARE_BUTTON_VIEW_ID = "com.instagram.android:id/direct_share_button"

    // View IDs unique to Instagram Home Feed and Comments sheet to immediately exclude those screens.
    val EXCLUDED_SCREEN_VIEW_IDS: Set<String> = setOf(
        // Home Feed
        "com.instagram.android:id/main_feed_action_bar",
        "com.instagram.android:id/reels_tray_container",
        "com.instagram.android:id/row_feed_profile_header",
        // Comments sheet (has no EditText)
        "com.instagram.android:id/comment_composer_parent_updated",
        "com.instagram.android:id/bottom_sheet_content_container",
        "com.instagram.android:id/comment_overswipe_dismiss_container"
    )

    // =========================================================================
    // 2. SCREEN-FRACTION LAYOUT FINGERPRINT BOUNDS — CALIBRATED FROM TreeDump
    //    Reference screen: 1260x2800
    //    - username: left 0.137, top 0.828, right 0.417, bottom 0.849 (Button)
    //    - profile pic: left 0.042, top 0.817, right 0.137, bottom 0.860 (ImageView)
    //    - caption: left 0.042, top 0.864, right 0.864, bottom 0.896
    //    - right action column: x 0.864..0.979, y 0.445..0.894
    // =========================================================================

    // Tolerance added around zone boundaries so layout matching works across phones/aspect ratios.
    const val POSITION_TOLERANCE = 0.05f

    // Bottom-left creator profile icon zone (fractions of screen W/H)
    const val PROFILE_ICON_MIN_X = 0.02f
    const val PROFILE_ICON_MAX_X = 0.18f
    const val PROFILE_ICON_MIN_Y = 0.65f
    const val PROFILE_ICON_MAX_Y = 0.92f
    const val PROFILE_ICON_MAX_WIDTH_FRAC = 0.18f
    const val PROFILE_ICON_MAX_HEIGHT_FRAC = 0.10f

    // Bottom-left creator username zone (fractions of screen W/H)
    const val USERNAME_MIN_X = 0.10f
    const val USERNAME_MAX_X = 0.80f
    const val USERNAME_MIN_Y = 0.65f
    const val USERNAME_MAX_Y = 0.92f
    // Max vertical centerY difference between profile icon and username on the same row
    const val PROFILE_USERNAME_MAX_Y_DIFF = 0.06f

    // Bottom-left caption zone (fractions of screen W/H)
    const val CAPTION_MIN_X = 0.02f
    const val CAPTION_MAX_X = 0.88f
    const val CAPTION_MIN_Y = 0.72f
    const val CAPTION_MAX_Y = 0.94f

    // Right-side vertical action column (Like / Comment / Share) (fractions of screen W/H)
    const val RIGHT_COL_MIN_X = 0.84f
    const val RIGHT_COL_MAX_X = 1.00f
    const val RIGHT_COL_MIN_Y = 0.42f
    const val RIGHT_COL_MAX_Y = 0.92f
    const val RIGHT_COL_MAX_BTN_WIDTH_FRAC = 0.22f
    const val RIGHT_COL_MIN_BUTTONS = 3
    const val RIGHT_COL_MIN_Y_GAP_FRAC = 0.035f
    const val RIGHT_COL_MIN_VERTICAL_SPAN_FRAC = 0.12f
    const val RIGHT_COL_MAX_X_SPREAD_FRAC = 0.10f

    // Reels player never shows a visible EditText; Share sheet, Search, and DMs do.
    const val EXCLUDE_IF_EDIT_TEXT_VISIBLE = true

    // Bottom navigation bar tab exclusion (prevents Home / Search / Profile from matching Reels)
    const val BOTTOM_BAR_MIN_TOP_FRAC = 0.86f
    const val BOTTOM_BAR_Y_TOLERANCE = 0.035f
    const val BOTTOM_BAR_MIN_TABS = 3

    // =========================================================================
    // 3. STATE MACHINE & COUNTING TIMING CONSTANTS
    // =========================================================================

    const val ACTIVE_DEBOUNCE_MS = 300L        // Layout must be present continuously for 300ms -> ACTIVE
    const val INACTIVE_DEBOUNCE_MS = 400L      // Layout must be missing continuously for 400ms -> INACTIVE
    const val IDENTITY_STABILITY_MS = 400L     // New reel identity must stay stable for 300-500ms
    const val COUNT_COOLDOWN_MS = 700L         // Minimum cooldown between any two counts
    const val FLING_GRACE_MS = 450L            // Unused by counting path (touch interaction events not required)
    const val RECENT_SWIPE_WINDOW_MS = 2500L   // Max age of swipe scroll paired with identity change
    const val TREE_SCAN_MIN_INTERVAL_MS = 120L // Lightweight throttle for non-scroll content updates
    const val TREE_DUMP_THROTTLE_MS = 2500L    // Min interval between automatic TreeDump logs when toggle is ON
    const val NON_REELS_LOG_THROTTLE_MS = 2000L // Min interval between non-Reels layout reason logs
    const val COUNTDOWN_DUMP_DELAY_SEC = 10    // Initial delay before first countdown TreeDump
    const val COUNTDOWN_SECOND_DUMP_DELAY_MS = 3000L // Delay between first and second countdown TreeDump
    const val MIN_HORIZONTAL_IGNORE_PX = 10    // Legacy threshold for horizontal scroll checks
    const val CAPTION_PREFIX_LENGTH = 40       // Number of caption chars included in Reel identity
    const val RECENT_IDENTITY_HISTORY_SIZE = 5 // Keep last 5 counted Reels to block backward-scroll recounts
    const val IDENTITY_HISTORY_EXPIRE_MS = 30 * 60_000L // Expire recent history after 30 min inactivity
    const val USE_SCROLL_DIRECTION_FOR_SKIP = false       // Log-only scrollDeltaY direction helper
}

class ScrollAccessibilityService : AccessibilityService() {

    private enum class ReelsState {
        INACTIVE,
        ACTIVE
    }

    private enum class CountTriggerReason {
        INACTIVE_TO_ACTIVE,
        ACTIVE_SWIPE
    }

    private data class ReelIdentity(
        val username: String,
        val captionPart: String
    ) {
        val isEmpty: Boolean
            get() = username.isEmpty() && captionPart.isEmpty()

        fun normalizedKey(): String = "$username|$captionPart"
    }

    private data class NodeCandidate(
        val rect: Rect,
        val leftFrac: Float,
        val topFrac: Float,
        val rightFrac: Float,
        val bottomFrac: Float,
        val centerXFrac: Float,
        val centerYFrac: Float,
        val widthFrac: Float,
        val heightFrac: Float,
        val viewId: String,
        val className: String,
        val text: String
    )

    private data class IgNavTabCandidate(
        val leftFrac: Float,
        val centerYFrac: Float,
        val isSelected: Boolean,
        val label: String
    )

    private data class ReelsLayoutSnapshot(
        val isReelsLayout: Boolean,
        val hasBottomLeftCreator: Boolean,
        val hasRightActionColumn: Boolean,
        val hasVisibleEditText: Boolean = false,
        val hasExcludedScreenId: Boolean = false,
        val hasVisibleClipsPager: Boolean = false,
        val clipsPagerWidthFrac: Float = 0f,
        val clipsPagerHeightFrac: Float = 0f,
        val hasFullScreenClipsPager: Boolean = false,
        val hasCommentThreadEditText: Boolean = false,
        val selectedNonReelsTab: String = "",
        val isAd: Boolean = false,
        val adMatchedLabel: String = "",
        val isTransitioning: Boolean,
        val identity: ReelIdentity,
        val nodesVisited: Int = 0,
        val debugReason: String
    ) {
        val isOverlayReelsVisible: Boolean
            get() = isReelsLayout &&
                hasFullScreenClipsPager &&
                !hasCommentThreadEditText &&
                selectedNonReelsTab.isEmpty()

        fun overlayDebugMetrics(): String {
            val wPct = (clipsPagerWidthFrac * 100f).toInt()
            val hPct = (clipsPagerHeightFrac * 100f).toInt()
            val tab = selectedNonReelsTab.ifEmpty { "none" }
            return "container=${wPct}%x${hPct}% | rightCol=$hasRightActionColumn | logo=false | selectedTab=$tab"
        }
    }

    private data class ScrollEventData(
        val packageName: String,
        val eventClass: String,
        val sourceViewId: String,
        val sourceClass: String,
        val scrollX: Int,
        val scrollY: Int,
        val scrollDeltaX: Int,
        val scrollDeltaY: Int,
        val fromIndex: Int,
        val toIndex: Int,
        val timestampMs: Long
    )

    private class PerfStatsTracker {
        private var windowStartMs: Long = System.currentTimeMillis()
        private var scans: Int = 0
        private var totalDurationMs: Double = 0.0
        private var maxDurationMs: Double = 0.0
        private var totalNodesVisited: Long = 0L
        private var lastSlowWarnMs: Long = 0L

        fun recordScan(
            durationMs: Double,
            nodesVisited: Int,
            platformName: String,
            nowMs: Long,
            logger: (String) -> Unit
        ) {
            scans++
            totalDurationMs += durationMs
            if (durationMs > maxDurationMs) {
                maxDurationMs = durationMs
            }
            totalNodesVisited += nodesVisited.toLong()

            if (durationMs > OverlayPlayerConfig.SLOW_SCAN_WARN_MS &&
                nowMs - lastSlowWarnMs >= OverlayPlayerConfig.SLOW_SCAN_WARN_THROTTLE_MS
            ) {
                lastSlowWarnMs = nowMs
                logger(
                    String.format(
                        Locale.US,
                        "PerfWarn: slow %s scan took %.2fms (>%.0fms), nodes=%d",
                        platformName,
                        durationMs,
                        OverlayPlayerConfig.SLOW_SCAN_WARN_MS,
                        nodesVisited
                    )
                )
            }

            val windowElapsedMs = nowMs - windowStartMs
            if (windowElapsedMs >= OverlayPlayerConfig.PERF_SUMMARY_INTERVAL_MS && scans > 0) {
                val elapsedSec = (windowElapsedMs.coerceAtLeast(1L)) / 1000.0
                val scansPerSec = scans.toDouble() / elapsedSec
                val avgMs = totalDurationMs / scans.toDouble()
                val nodesAvg = totalNodesVisited.toDouble() / scans.toDouble()
                logger(
                    String.format(
                        Locale.US,
                        "PerfStats: scans=%d, avg=%.2fms, max=%.2fms, nodes avg=%.1f, scans/sec=%.2f",
                        scans,
                        avgMs,
                        maxDurationMs,
                        nodesAvg,
                        scansPerSec
                    )
                )
                windowStartMs = nowMs
                scans = 0
                totalDurationMs = 0.0
                maxDurationMs = 0.0
                totalNodesVisited = 0L
            }
        }

        fun resetWindow(nowMs: Long = System.currentTimeMillis()) {
            windowStartMs = nowMs
            scans = 0
            totalDurationMs = 0.0
            maxDurationMs = 0.0
            totalNodesVisited = 0L
        }
    }

    private sealed interface DetectionEvalPayload {
        data class NullWindow(
            val isWindowStateChanged: Boolean,
            val now: Long
        ) : DetectionEvalPayload

        data class ExternalPackage(
            val topPkg: String,
            val isWindowStateChanged: Boolean,
            val now: Long
        ) : DetectionEvalPayload

        data class InstagramFrame(
            val topPkg: String,
            val snapshot: ReelsLayoutSnapshot?,
            val scrollEvents: List<ScrollEventData>,
            val isWindowStateChanged: Boolean,
            val now: Long
        ) : DetectionEvalPayload

        data class YouTubeFrame(
            val topPkg: String,
            val snapshot: YtShortsLayoutSnapshot?,
            val scrollEvents: List<ScrollEventData>,
            val isWindowStateChanged: Boolean,
            val now: Long
        ) : DetectionEvalPayload

        data class FacebookFrame(
            val topPkg: String,
            val snapshot: FbReelsLayoutSnapshot?,
            val scrollEvents: List<ScrollEventData>,
            val isWindowStateChanged: Boolean,
            val now: Long
        ) : DetectionEvalPayload
    }

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val fileLogDispatcher = Dispatchers.IO.limitedParallelism(1)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val detectDispatcher = Dispatchers.Default.limitedParallelism(1)

    // Cached configurations for zero-latency enforcement checks
    @Volatile
    private var cachedDailyGoal = 200
    @Volatile
    private var cachedTodayTotal = 0
    @Volatile
    private var cachedDailyProtectionEnabled = false
    @Volatile
    private var cachedVibrationsEnabled = true
    @Volatile
    private var cachedFocusModeEnabled = false
    @Volatile
    private var lastFocusBlockTimeMs = 0L
    private var lastRoastTime = 0L

    // Scroll coordinate tracking for pre-API 30 vertical scroll fallback
    private var lastScrollEventY = -1
    private var lastScrollEventX = -1
    private var lastScrollFromIndex = -1
    private var lastScrollToIndex = -1

    // Instagram Reels state machine
    @Volatile
    private var reelsState: ReelsState = ReelsState.INACTIVE
    @Volatile
    private var reelsPresentSinceMs: Long? = null
    @Volatile
    private var reelsMissingSinceMs: Long? = null
    @Volatile
    private var pendingIdentityCandidate: ReelIdentity? = null
    private var pendingIdentitySinceMs: Long = 0L
    private var pendingInitialReelCount = false

    // Instagram Reels counting & duplicate protection
    private val instaRecentCountedIdentities = ArrayDeque<ReelIdentity>()
    private var lastCountedReelIdentity: ReelIdentity? = null
    private var lastInstagramCountTimeMs = 0L
    private var lastFingerSwipeScrollTimeMs = 0L
    private var hasUnconsumedFingerSwipe = false
    private var lastLoggedSkippedInstaAdKey: String? = null
    private var lastLoggedDuplicateInstaKey: String? = null

    // Debug TreeDump & ReelCount file-log state
    @Volatile
    private var lastTreeDumpTimeMs = 0L
    private var lastNonReelsReasonLogTimeMs = 0L
    private var countdownDumpJob: Job? = null

    private var serviceStopJob: Job? = null

    // YouTube Shorts state machine & counting (reel_recycler + right-side vertical column fingerprint)
    @Volatile
    private var ytShortsState: ReelsState = ReelsState.INACTIVE
    @Volatile
    private var ytPresentSinceMs: Long? = null
    @Volatile
    private var ytMissingSinceMs: Long? = null

    @Volatile
    private var ytPendingCount = false
    private var ytPendingStartedAtMs = 0L
    private var ytPendingReason = ""
    private var ytStableIdentity: YtShortIdentity? = null
    private var ytStableSinceMs = 0L

    // Last 5 counted YouTube Short identities (duplicate protection)
    private val ytRecentCountedIdentities = ArrayDeque<YtShortIdentity>()
    private var lastCountedYtShortIdentity: YtShortIdentity? = null
    private var lastYtCountTimeMs = 0L
    private var lastYtScrollHintTimeMs = 0L
    private var lastYtNonShortsReasonLogTimeMs = 0L
    private var lastLoggedSkippedYtAdKey: String? = null

    // Legacy YouTube Shorts cache fields (kept intact for reference)
    private var lastYtShortsCheckTime = 0L
    private var cachedIsYtShorts = false

    // Facebook Reels state machine & unified-loop state (com.facebook.katana & com.facebook.lite)
    @Volatile
    private var isServiceDestroyed = false
    @Volatile
    private var fbInForeground = false
    @Volatile
    private var fbReelsState: ReelsState = ReelsState.INACTIVE
    @Volatile
    private var fbIsFrozen = false
    @Volatile
    private var fbPresentSinceMs: Long? = null
    @Volatile
    private var fbMissingSinceMs: Long? = null
    private var fbActivePackageName: String = FacebookReelsConfig.PACKAGE_MAIN

    @Volatile
    private var fbPendingCount = false
    private var fbPendingStartedAtMs = 0L
    private var fbPendingReason = ""
    private var fbStableIdentity: FbReelIdentity? = null
    private var fbStableSinceMs = 0L
    private val fbRecentCountedIdentities = ArrayDeque<FbReelIdentity>()
    private var lastCountedFbReelIdentity: FbReelIdentity? = null
    private var lastFbCountTimeMs = 0L
    private var lastFbNonReelsReasonLogTimeMs = 0L

    private enum class SocialPlatform(val logName: String) {
        INSTAGRAM("instagram"),
        YOUTUBE("youtube"),
        FACEBOOK("facebook")
    }

    private data class TopAppWindow(
        val packageName: String,
        val root: AccessibilityNodeInfo
    )

    // Separate overlay visibility tracking (show after 300ms stable; hide immediately on miss)
    @Volatile
    private var instaOverlayPresentSinceMs: Long? = null
    @Volatile
    private var ytOverlayPresentSinceMs: Long? = null
    @Volatile
    private var fbOverlayPresentSinceMs: Long? = null

    private var overlayGuardNullTicks: Int = 0
    private var overlayGuardFirstNullMs: Long = 0L
    @Volatile
    private var lastOverlayVisibilityChangeMs: Long = 0L

    // Single background detection loop state & IPC/event coalescing
    private val detectWakeChannel = Channel<Unit>(Channel.CONFLATED)
    private var detectionLoopJob: Job? = null
    @Volatile
    private var isScreenOn: Boolean = true
    @Volatile
    private var foregroundHintPkg: String = ""
    private val eventSeq = AtomicLong(0L)
    private val lastBurstSignalMs = AtomicLong(0L)
    private val pendingWindowStateChanged = AtomicBoolean(false)
    private val pendingWindowsChanged = AtomicBoolean(false)
    private val pendingContentChanged = AtomicBoolean(false)
    private val pendingScrollEvents = ConcurrentLinkedQueue<ScrollEventData>()
    @Volatile
    private var lastRootRefreshTimeMs: Long = 0L
    @Volatile
    private var lastMarkedActiveIstDayNumber: Long = -1L
    private val perfStatsTracker = PerfStatsTracker()

    // Screen on/off receiver: stop detection loop & reset on SCREEN_OFF; resume on SCREEN_ON if needed
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    stopDetectionLoop()
                    logReelCount("screen off -> resetting IG Reels, YT Shorts & FB Reels state to INACTIVE (preserving lastCountedIdentity)")
                    hideAllOverlays(reason = "window changed", packageName = _currentApp.value)
                    resetReelsRuntimeState(preserveLastCountedIdentity = true)
                    resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "screen_off")
                    resetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "screen_off")
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    if (shouldDetectionLoopStayActive()) {
                        lastBurstSignalMs.set(System.currentTimeMillis())
                        eventSeq.incrementAndGet()
                        ensureDetectionLoopRunning()
                        detectWakeChannel.trySend(Unit)
                    }
                }
            }
        }
    }
    private var isScreenReceiverRegistered = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || isServiceDestroyed) return

        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) return

        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isWindowsChanged = eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isContentChanged = eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

        val eventPkg = event.packageName?.toString() ?: ""
        val eventClass = event.className?.toString() ?: ""
        val now = System.currentTimeMillis()

        // Ignore our own overlay View updates; only our own Activity opening or windows change matters.
        if (eventPkg == applicationContext.packageName) {
            val isOwnActivityOpened = isWindowStateChanged && eventClass.endsWith("Activity")
            if (!isOwnActivityOpened && !isWindowsChanged) return
            if (isWindowsChanged && !isOwnActivityOpened && now - lastOverlayVisibilityChangeMs < 600L) {
                return
            }
        }

        if (isWindowsChanged && eventPkg.isEmpty() && now - lastOverlayVisibilityChangeMs < 600L) {
            return
        }

        // Keyboard or notification shade events must never trigger app-exit or tree scans
        if (isInputMethodPackage(eventPkg) || eventPkg.contains("systemui", ignoreCase = true)) {
            return
        }

        // Fast zero-IPC exit when OS announces an explicit external non-transient window switch
        if (isWindowStateChanged &&
            eventPkg.isNotEmpty() &&
            !isSupportedSocialPackage(eventPkg) &&
            !isTransientOverlayPackage(eventPkg)
        ) {
            foregroundHintPkg = ""
            onLeftSupportedApps(eventPkg, reason = "window changed", elapsedMs = 0L)
            if (!isHomeOrRecentsPackage(eventPkg)) {
                scheduleServiceStop()
            }
            stopDetectionLoop()
            return
        }

        if (isSupportedSocialPackage(eventPkg)) {
            foregroundHintPkg = eventPkg
            serviceStopJob?.cancel()
            if (isTargetSocialAppPackage(eventPkg)) {
                markTargetAppOpenedTodayIfNeeded()
            }
        }

        if (isScrollEvent) {
            val src = try { event.source } catch (_: Exception) { null }
            val srcId = try { src?.viewIdResourceName ?: "" } catch (_: Exception) { "" }
            val srcCls = try { src?.className?.toString() ?: "" } catch (_: Exception) { "" }
            safeRecycle(src)

            val deltaX = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) event.scrollDeltaX else 0
            val deltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) event.scrollDeltaY else -1

            // Bound queue to avoid stale scroll accumulation under burst load
            while (pendingScrollEvents.size >= 16) {
                pendingScrollEvents.poll()
            }
            pendingScrollEvents.offer(
                ScrollEventData(
                    packageName = eventPkg,
                    eventClass = eventClass,
                    sourceViewId = srcId,
                    sourceClass = srcCls,
                    scrollX = event.scrollX,
                    scrollY = event.scrollY,
                    scrollDeltaX = deltaX,
                    scrollDeltaY = deltaY,
                    fromIndex = event.fromIndex,
                    toIndex = event.toIndex,
                    timestampMs = now
                )
            )
            lastBurstSignalMs.set(now)
        }

        if (isWindowStateChanged) {
            pendingWindowStateChanged.set(true)
            lastBurstSignalMs.set(now)
        }
        if (isWindowsChanged) {
            pendingWindowsChanged.set(true)
            lastBurstSignalMs.set(now)
        }
        if (isContentChanged) {
            pendingContentChanged.set(true)
        }

        if (isScreenOn && (shouldDetectionLoopStayActive() || isWindowStateChanged || isWindowsChanged)) {
            eventSeq.incrementAndGet()
            if (isSupportedSocialPackage(eventPkg) || shouldDetectionLoopStayActive()) {
                ensureDetectionLoopRunning()
                detectWakeChannel.trySend(Unit)
            }
        }
    }

    // =========================================================================
    // STEP 1: DEBUG ACCESSIBILITY TREE DUMP (TAG: "TreeDump")
    // =========================================================================

    private fun startCountdownDumpInternal(commentsOpen: Boolean, facebookOnly: Boolean = false) {
        countdownDumpJob?.cancel()
        _countdownCommentsMode.value = commentsOpen && !facebookOnly
        _countdownFacebookMode.value = facebookOnly
        countdownDumpJob = serviceScope.launch {
            try {
                for (sec in InstagramReelsConfig.COUNTDOWN_DUMP_DELAY_SEC downTo 1) {
                    _countdownRemainingSeconds.value = sec
                    delay(1000L)
                }
                _countdownRemainingSeconds.value = 0

                val firstReason = when {
                    facebookOnly -> "countdown dump (Facebook)"
                    commentsOpen -> "countdown dump (comments open)"
                    else -> "countdown dump"
                }
                val secondReason = when {
                    facebookOnly -> "countdown dump #2 (Facebook)"
                    commentsOpen -> "countdown dump #2 (comments open)"
                    else -> "countdown dump #2"
                }

                captureCountdownDumpIfSupportedApp(firstReason, facebookOnly)

                delay(InstagramReelsConfig.COUNTDOWN_SECOND_DUMP_DELAY_MS)

                captureCountdownDumpIfSupportedApp(secondReason, facebookOnly)
            } finally {
                _countdownRemainingSeconds.value = null
                _countdownCommentsMode.value = false
                _countdownFacebookMode.value = false
            }
        }
    }

    private suspend fun captureCountdownDumpIfSupportedApp(reason: String, facebookOnly: Boolean = false) {
        withContext(detectDispatcher) {
            val topWindow = getTopApplicationWindow()
            val rootPkg = topWindow?.packageName ?: ""
            val effectivePkg = rootPkg.ifEmpty { _currentApp.value }
            val isFacebookPkg = FacebookReelsConfig.isSupportedFacebookPackage(effectivePkg) ||
                    effectivePkg.contains("facebook", ignoreCase = true)
            val isSupportedDumpPkg = if (facebookOnly) {
                isFacebookPkg
            } else {
                effectivePkg.contains("instagram", ignoreCase = true) ||
                    effectivePkg.contains("youtube", ignoreCase = true) ||
                    isFacebookPkg
            }

            if (topWindow != null && isSupportedDumpPkg) {
                try {
                    dumpAccessibilityTree(topWindow.root, reason)
                } finally {
                    safeRecycle(topWindow.root)
                }
            } else {
                safeRecycle(topWindow?.root)
                val expectedLabel = if (facebookOnly) "Facebook" else "Instagram, YouTube, or Facebook"
                Log.d(
                    TAG_TREE_DUMP,
                    "Countdown dump skipped ($reason): current package is not $expectedLabel (rootPkg=$rootPkg, currentApp=${_currentApp.value})"
                )
            }
        }
    }

    private fun maybeTriggerTreeDump(root: AccessibilityNodeInfo, snapshot: ReelsLayoutSnapshot) {
        val now = System.currentTimeMillis()

        // Continuous TreeDump toggle: trigger ONLY when Instagram Reels is open.
        if (_treeDumpEnabled.value && (snapshot.isReelsLayout || reelsState == ReelsState.ACTIVE)) {
            if (now - lastTreeDumpTimeMs >= InstagramReelsConfig.TREE_DUMP_THROTTLE_MS) {
                lastTreeDumpTimeMs = now
                dumpAccessibilityTree(root, "toggle ON (Reels open)")
            }
        }
    }

    private fun maybeTriggerYouTubeTreeDump(root: AccessibilityNodeInfo, snapshot: YtShortsLayoutSnapshot) {
        val now = System.currentTimeMillis()

        // Continuous TreeDump toggle: trigger when YouTube Shorts is open/matched.
        if (_treeDumpEnabled.value && (snapshot.isShortsLayout || ytShortsState == ReelsState.ACTIVE)) {
            if (now - lastTreeDumpTimeMs >= InstagramReelsConfig.TREE_DUMP_THROTTLE_MS) {
                lastTreeDumpTimeMs = now
                dumpAccessibilityTree(root, "toggle ON (YT Shorts open)")
            }
        }
    }

    private fun maybeTriggerFacebookTreeDump(root: AccessibilityNodeInfo, snapshot: FbReelsLayoutSnapshot) {
        val now = System.currentTimeMillis()

        // Continuous TreeDump toggle: trigger when Facebook Reels is open/matched.
        if (_treeDumpEnabled.value && (snapshot.isReelsLayout || fbReelsState == ReelsState.ACTIVE)) {
            if (now - lastTreeDumpTimeMs >= InstagramReelsConfig.TREE_DUMP_THROTTLE_MS) {
                lastTreeDumpTimeMs = now
                dumpAccessibilityTree(root, "toggle ON (FB Reels open)")
            }
        }
    }

    /**
     * Logs a ReelCount line to both Logcat (tag: "ReelCount") and context.filesDir/debug/reelcount.txt
     * with a timestamp and ~500 KB cap.
     */
    private fun logReelCount(message: String) {
        Log.d(TAG_REEL_COUNT, message)
        val timestamp = DebugLogManager.currentTimestamp()
        val line = "[$timestamp] $message\n"
        val appCtx = applicationContext
        serviceScope.launch(fileLogDispatcher) {
            DebugLogManager.appendReelCount(appCtx, line)
        }
    }

    private fun appendTreeDumpToFile(content: String) {
        val appCtx = applicationContext
        serviceScope.launch(fileLogDispatcher) {
            DebugLogManager.appendTreeDump(appCtx, content)
        }
    }

    /**
     * Dumps the entire accessibility tree to Logcat with tag "TreeDump" AND appends the exact
     * same output to context.filesDir/debug/treedump.txt (capped at ~500 KB).
     * Prints screen width & height, plus for every node:
     * depth, className, viewIdResourceName, text, contentDescription, isVisibleToUser,
     * isClickable, isLongClickable, isEditable, childCount, bounds (Rect), and fractional bounds.
     */
    fun dumpAccessibilityTree(root: AccessibilityNodeInfo?, triggerReason: String = "manual") {
        val timestamp = DebugLogManager.currentTimestamp()
        if (root == null) {
            val abortLine = "[$timestamp] TreeDump aborted ($triggerReason): root is null"
            Log.d(TAG_TREE_DUMP, abortLine)
            appendTreeDumpToFile("$abortLine\n")
            return
        }
        val (screenW, screenH) = getScreenDimensions()
        val out = StringBuilder(16_384)
        val header = "================ TREE DUMP START | $timestamp | reason=$triggerReason ================"
        val meta = "screenWidth=$screenW screenHeight=$screenH package=${root.packageName}"
        val footer = "================= TREE DUMP END | $timestamp | reason=$triggerReason ================="

        Log.d(TAG_TREE_DUMP, header)
        Log.d(TAG_TREE_DUMP, meta)
        out.append('\n')
        out.appendLine(header)
        out.appendLine(meta)

        val rootPkg = try { root.packageName?.toString() ?: "" } catch (_: Exception) { "" }
        if (rootPkg.contains("youtube", ignoreCase = true)) {
            val ytSummaryLines = YouTubeShortsDetector.formatDebugSummaryLines(root, screenW, screenH)
            for (summaryLine in ytSummaryLines) {
                Log.d(TAG_TREE_DUMP, summaryLine)
                out.appendLine(summaryLine)
            }
        } else if (FacebookReelsConfig.isSupportedFacebookPackage(rootPkg) ||
            rootPkg.contains("facebook", ignoreCase = true)
        ) {
            val fbSummaryLines = FacebookReelsDetector.formatDebugSummaryLines(root, screenW, screenH, rootPkg)
            for (summaryLine in fbSummaryLines) {
                Log.d(TAG_TREE_DUMP, summaryLine)
                out.appendLine(summaryLine)
            }
        }

        dumpNodeRecursive(root, depth = 0, screenW = screenW, screenH = screenH, out = out)

        Log.d(TAG_TREE_DUMP, footer)
        out.appendLine(footer)

        appendTreeDumpToFile(out.toString())
    }

    private fun dumpNodeRecursive(
        node: AccessibilityNodeInfo,
        depth: Int,
        screenW: Int,
        screenH: Int,
        out: StringBuilder
    ) {
        try {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val indent = "  ".repeat(depth.coerceAtMost(20))
            val cls = try { node.className?.toString() ?: "null" } catch (_: Exception) { "err" }
            val id = try { node.viewIdResourceName ?: "null" } catch (_: Exception) { "err" }
            val text = try { node.text?.toString()?.replace("\n", "\\n") ?: "null" } catch (_: Exception) { "err" }
            val desc = try { node.contentDescription?.toString()?.replace("\n", "\\n") ?: "null" } catch (_: Exception) { "err" }
            val visible = try { node.isVisibleToUser } catch (_: Exception) { false }
            val clickable = try { node.isClickable } catch (_: Exception) { false }
            val longClickable = try { node.isLongClickable } catch (_: Exception) { false }
            val editable = try { node.isEditable } catch (_: Exception) { false }
            val childCount = try { node.childCount } catch (_: Exception) { 0 }

            val fracInfo = if (screenW > 0 && screenH > 0) {
                String.format(
                    Locale.US,
                    "leftFrac=%.3f topFrac=%.3f rightFrac=%.3f bottomFrac=%.3f",
                    rect.left.toFloat() / screenW,
                    rect.top.toFloat() / screenH,
                    rect.right.toFloat() / screenW,
                    rect.bottom.toFloat() / screenH
                )
            } else {
                "leftFrac=n/a topFrac=n/a rightFrac=n/a bottomFrac=n/a"
            }

            val line = "${indent}depth=$depth | class=$cls | id=$id | text=$text | desc=$desc | visible=$visible | clickable=$clickable | longClickable=$longClickable | editable=$editable | childCount=$childCount | bounds=$rect | $fracInfo"
            Log.d(TAG_TREE_DUMP, line)
            out.appendLine(line)

            for (i in 0 until childCount) {
                val child = try { node.getChild(i) } catch (_: Exception) { null }
                if (child != null) {
                    try {
                        dumpNodeRecursive(child, depth + 1, screenW, screenH, out)
                    } finally {
                        safeRecycle(child)
                    }
                }
            }
        } catch (e: Exception) {
            val errLine = "Error dumping node at depth=$depth: ${e.message}"
            Log.e(TAG_TREE_DUMP, errLine, e)
            out.appendLine(errLine)
        }
    }

    // =========================================================================
    // STEP 2A: INSTAGRAM REELS LAYOUT FINGERPRINT & IDENTITY EXTRACTION
    // =========================================================================

    private fun inspectInstagramReelsLayout(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): ReelsLayoutSnapshot {
        val snapshot = evaluateInstagramReelsLayout(root, screenW, screenH)
        if (!snapshot.isReelsLayout) {
            val now = System.currentTimeMillis()
            if (now - lastNonReelsReasonLogTimeMs >= InstagramReelsConfig.NON_REELS_LOG_THROTTLE_MS) {
                lastNonReelsReasonLogTimeMs = now
                logReelCount("layout not Reels: ${snapshot.debugReason}")
            }
        }
        return snapshot
    }

    private data class IgBfsQueueNode(
        val node: AccessibilityNodeInfo,
        val depth: Int,
        val isRoot: Boolean
    )

    private fun evaluateInstagramReelsLayout(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): ReelsLayoutSnapshot {
        if (screenW <= 0 || screenH <= 0) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                isTransitioning = false,
                identity = ReelIdentity("", ""),
                nodesVisited = 0,
                debugReason = "invalid screen dimensions"
            )
        }

        val nodesVisitedCount = IntArray(1)
        val hasVisibleClipsPager = BooleanArray(1)
        val bestPagerArea = FloatArray(1)
        val bestPagerWFrac = FloatArray(1)
        val bestPagerHFrac = FloatArray(1)
        val hasCommentThreadEditText = BooleanArray(1)
        val hasVisibleEditText = BooleanArray(1)

        // ID-first fast reject: query clips_viewer_view_pager before walking the tree.
        val pagerNodes = try {
            root.findAccessibilityNodeInfosByViewId(InstagramReelsConfig.REELS_PAGER_ID)
        } catch (_: Exception) {
            null
        }
        try {
            if (!pagerNodes.isNullOrEmpty()) {
                val rect = Rect()
                for (pagerNode in pagerNodes) {
                    nodesVisitedCount[0]++
                    val visible = try { pagerNode.isVisibleToUser } catch (_: Exception) { false }
                    if (!visible) continue
                    pagerNode.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0 &&
                        rect.right > 0 && rect.bottom > 0 &&
                        rect.left < screenW && rect.top < screenH
                    ) {
                        hasVisibleClipsPager[0] = true
                        val clippedWFrac = (rect.right.coerceIn(0, screenW) - rect.left.coerceIn(0, screenW)).toFloat() / screenW
                        val clippedHFrac = (rect.bottom.coerceIn(0, screenH) - rect.top.coerceIn(0, screenH)).toFloat() / screenH
                        val area = clippedWFrac * clippedHFrac
                        if (area > bestPagerArea[0]) {
                            bestPagerArea[0] = area
                            bestPagerWFrac[0] = clippedWFrac
                            bestPagerHFrac[0] = clippedHFrac
                        }
                    }
                }
            }
        } finally {
            if (pagerNodes != null) {
                for (pagerNode in pagerNodes) {
                    safeRecycle(pagerNode)
                }
            }
        }

        if (!hasVisibleClipsPager[0]) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                hasVisibleEditText = false,
                hasExcludedScreenId = false,
                hasVisibleClipsPager = false,
                clipsPagerWidthFrac = 0f,
                clipsPagerHeightFrac = 0f,
                hasFullScreenClipsPager = false,
                hasCommentThreadEditText = false,
                selectedNonReelsTab = "",
                isTransitioning = false,
                identity = ReelIdentity("", ""),
                nodesVisited = nodesVisitedCount[0],
                debugReason = "missing clips_viewer_view_pager"
            )
        }

        // Fast ID check for comment thread EditText
        val commentEditNodes = try {
            root.findAccessibilityNodeInfosByViewId(InstagramReelsConfig.COMMENT_THREAD_EDITTEXT_ID)
        } catch (_: Exception) {
            null
        }
        try {
            if (!commentEditNodes.isNullOrEmpty()) {
                hasCommentThreadEditText[0] = true
                for (n in commentEditNodes) {
                    nodesVisitedCount[0]++
                    val visible = try { n.isVisibleToUser } catch (_: Exception) { false }
                    if (visible) {
                        hasVisibleEditText[0] = true
                        break
                    }
                }
            }
        } finally {
            if (commentEditNodes != null) {
                for (n in commentEditNodes) {
                    safeRecycle(n)
                }
            }
        }

        val hasFullScreenClipsPager =
            bestPagerWFrac[0] >= OverlayPlayerConfig.MIN_PLAYER_WIDTH_FRAC &&
                bestPagerHFrac[0] >= OverlayPlayerConfig.MIN_PLAYER_HEIGHT_FRAC

        if (InstagramReelsConfig.EXCLUDE_IF_EDIT_TEXT_VISIBLE && hasVisibleEditText[0]) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                hasVisibleEditText = true,
                hasExcludedScreenId = false,
                hasVisibleClipsPager = true,
                clipsPagerWidthFrac = bestPagerWFrac[0],
                clipsPagerHeightFrac = bestPagerHFrac[0],
                hasFullScreenClipsPager = hasFullScreenClipsPager,
                hasCommentThreadEditText = hasCommentThreadEditText[0],
                selectedNonReelsTab = "",
                isTransitioning = false,
                identity = ReelIdentity("", ""),
                nodesVisited = nodesVisitedCount[0],
                debugReason = "visible EditText (comments/search/DM/share sheet)"
            )
        }

        val profileCandidates = ArrayList<NodeCandidate>()
        val usernameCandidates = ArrayList<NodeCandidate>()
        val captionCandidates = ArrayList<NodeCandidate>()
        val rightColumnCandidates = ArrayList<NodeCandidate>()
        val bottomTabCandidates = ArrayList<IgNavTabCandidate>()

        val exactLikeFound = BooleanArray(1)
        val exactCommentFound = BooleanArray(1)
        val exactShareFound = BooleanArray(1)
        val hasExcludedId = BooleanArray(1)
        val hasAdLabel = BooleanArray(1)
        val adMatchedLabel = arrayOf("")

        collectLayoutCandidatesBoundedBfs(
            root = root,
            screenW = screenW,
            screenH = screenH,
            profileCandidates = profileCandidates,
            usernameCandidates = usernameCandidates,
            captionCandidates = captionCandidates,
            rightColumnCandidates = rightColumnCandidates,
            bottomTabCandidates = bottomTabCandidates,
            exactLikeFound = exactLikeFound,
            exactCommentFound = exactCommentFound,
            exactShareFound = exactShareFound,
            hasVisibleEditText = hasVisibleEditText,
            hasExcludedId = hasExcludedId,
            hasVisibleClipsPager = hasVisibleClipsPager,
            bestPagerArea = bestPagerArea,
            bestPagerWFrac = bestPagerWFrac,
            bestPagerHFrac = bestPagerHFrac,
            hasCommentThreadEditText = hasCommentThreadEditText,
            hasAdLabel = hasAdLabel,
            adMatchedLabel = adMatchedLabel,
            nodesVisitedCount = nodesVisitedCount
        )

        val finalFullScreenClipsPager =
            hasVisibleClipsPager[0] &&
                bestPagerWFrac[0] >= OverlayPlayerConfig.MIN_PLAYER_WIDTH_FRAC &&
                bestPagerHFrac[0] >= OverlayPlayerConfig.MIN_PLAYER_HEIGHT_FRAC
        val selectedNonReelsTab = detectSelectedInstagramNonReelsTab(bottomTabCandidates)

        if (hasExcludedId[0]) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                hasVisibleEditText = hasVisibleEditText[0],
                hasExcludedScreenId = true,
                hasVisibleClipsPager = hasVisibleClipsPager[0],
                clipsPagerWidthFrac = bestPagerWFrac[0],
                clipsPagerHeightFrac = bestPagerHFrac[0],
                hasFullScreenClipsPager = finalFullScreenClipsPager,
                hasCommentThreadEditText = hasCommentThreadEditText[0],
                selectedNonReelsTab = selectedNonReelsTab,
                isTransitioning = false,
                identity = ReelIdentity("", ""),
                nodesVisited = nodesVisitedCount[0],
                debugReason = "excluded screen viewId visible"
            )
        }

        if (InstagramReelsConfig.EXCLUDE_IF_EDIT_TEXT_VISIBLE && hasVisibleEditText[0]) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                hasVisibleEditText = true,
                hasExcludedScreenId = false,
                hasVisibleClipsPager = hasVisibleClipsPager[0],
                clipsPagerWidthFrac = bestPagerWFrac[0],
                clipsPagerHeightFrac = bestPagerHFrac[0],
                hasFullScreenClipsPager = finalFullScreenClipsPager,
                hasCommentThreadEditText = hasCommentThreadEditText[0],
                selectedNonReelsTab = selectedNonReelsTab,
                isTransitioning = false,
                identity = ReelIdentity("", ""),
                nodesVisited = nodesVisitedCount[0],
                debugReason = "visible EditText (comments/search/DM/share sheet)"
            )
        }

        // --- Check 1: Bottom-left username + profile icon pair ---
        val matchedCreatorPairs = ArrayList<Pair<NodeCandidate, NodeCandidate>>() // (username, profileIcon)
        val yAlignTol = InstagramReelsConfig.PROFILE_USERNAME_MAX_Y_DIFF + InstagramReelsConfig.POSITION_TOLERANCE * 0.5f

        for (userNode in usernameCandidates) {
            val pairedAvatar = profileCandidates.firstOrNull { avatar ->
                val sameRow = abs(userNode.centerYFrac - avatar.centerYFrac) <= yAlignTol
                val avatarLeftOfUser = avatar.leftFrac <= userNode.leftFrac + 0.02f
                sameRow && avatarLeftOfUser
            }
            if (pairedAvatar != null) {
                matchedCreatorPairs.add(Pair(userNode, pairedAvatar))
            }
        }

        val hasBottomLeftCreator = matchedCreatorPairs.isNotEmpty()

        // --- Check 2: Right-side vertical Like / Comment / Share column ---
        val hasRightActionColumn = evaluateRightActionColumn(
            candidates = rightColumnCandidates,
            exactLikeFound = exactLikeFound[0],
            exactCommentFound = exactCommentFound[0],
            exactShareFound = exactShareFound[0]
        )

        val isReelsLayout = hasBottomLeftCreator && hasRightActionColumn

        // Detect mid-swipe animation where two reels' usernames appear on screen simultaneously
        val distinctUsernames = matchedCreatorPairs
            .map { normalizeUsername(it.first.text) }
            .filter { it.isNotEmpty() }
            .distinct()
        val isTransitioning = distinctUsernames.size > 1

        // Extract Reel Identity: username + caption prefix only (NO like/comment counts, NO audio)
        val primaryUserNode = matchedCreatorPairs.minByOrNull { it.first.topFrac }?.first
        val username = primaryUserNode?.let { normalizeUsername(it.text) } ?: ""

        val captionNode = selectCaptionCandidate(captionCandidates, primaryUserNode)
        val captionPart = captionNode?.let { normalizeCaptionPrefix(it.text) } ?: ""

        // If caption is empty, still allow the reel to count using the username alone
        val identity = if (isReelsLayout && !isTransitioning && username.isNotEmpty()) {
            ReelIdentity(
                username = username,
                captionPart = captionPart
            )
        } else {
            ReelIdentity("", "")
        }

        val wPct = (bestPagerWFrac[0] * 100f).toInt()
        val hPct = (bestPagerHFrac[0] * 100f).toInt()
        val reason = when {
            !hasBottomLeftCreator && !hasRightActionColumn -> "missing bottom-left creator & right column"
            !hasBottomLeftCreator -> "missing bottom-left username+avatar"
            !hasRightActionColumn -> "missing right-side vertical action column"
            hasCommentThreadEditText[0] -> "comment input visible"
            selectedNonReelsTab.isNotEmpty() -> "non-Reels tab '$selectedNonReelsTab' selected"
            !hasVisibleClipsPager[0] -> "missing clips_viewer_view_pager"
            !finalFullScreenClipsPager -> "clips_viewer_view_pager too small (${wPct}%x${hPct}%)"
            isTransitioning -> "transitioning (${distinctUsernames.size} usernames visible)"
            else -> "Reels layout matched"
        }

        return ReelsLayoutSnapshot(
            isReelsLayout = isReelsLayout,
            hasBottomLeftCreator = hasBottomLeftCreator,
            hasRightActionColumn = hasRightActionColumn,
            hasVisibleEditText = hasVisibleEditText[0],
            hasExcludedScreenId = false,
            hasVisibleClipsPager = hasVisibleClipsPager[0],
            clipsPagerWidthFrac = bestPagerWFrac[0],
            clipsPagerHeightFrac = bestPagerHFrac[0],
            hasFullScreenClipsPager = finalFullScreenClipsPager,
            hasCommentThreadEditText = hasCommentThreadEditText[0],
            selectedNonReelsTab = selectedNonReelsTab,
            isAd = hasAdLabel[0],
            adMatchedLabel = adMatchedLabel[0],
            isTransitioning = isTransitioning,
            identity = identity,
            nodesVisited = nodesVisitedCount[0],
            debugReason = reason
        )
    }

    private fun detectSelectedInstagramNonReelsTab(candidates: List<IgNavTabCandidate>): String {
        if (candidates.size < InstagramReelsConfig.BOTTOM_BAR_MIN_TABS) return ""
        for (tab in candidates) {
            if (!tab.isSelected) continue
            val lower = tab.label.trim().lowercase(Locale.US)
            if (lower.isEmpty() || lower.contains("reels") || lower.contains("clips")) continue
            val isKnownNonReelsTab = lower == "home" ||
                lower == "search" ||
                lower == "explore" ||
                lower == "search and explore" ||
                lower == "profile" ||
                lower == "create" ||
                lower == "new post" ||
                lower == "camera" ||
                lower == "shop" ||
                lower.startsWith("home") ||
                lower.startsWith("search") ||
                lower.startsWith("profile")
            if (!isKnownNonReelsTab) continue

            val sameRowSlots = ArrayList<Float>()
            for (other in candidates) {
                if (abs(other.centerYFrac - tab.centerYFrac) <= InstagramReelsConfig.BOTTOM_BAR_Y_TOLERANCE) {
                    if (sameRowSlots.none { existing -> abs(existing - other.leftFrac) < 0.08f }) {
                        sameRowSlots.add(other.leftFrac)
                    }
                }
            }
            if (sameRowSlots.size >= InstagramReelsConfig.BOTTOM_BAR_MIN_TABS &&
                sameRowSlots.any { it < 0.45f } &&
                sameRowSlots.any { it > 0.55f }
            ) {
                return lower
            }
        }
        return ""
    }

    private fun collectLayoutCandidatesBoundedBfs(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        profileCandidates: MutableList<NodeCandidate>,
        usernameCandidates: MutableList<NodeCandidate>,
        captionCandidates: MutableList<NodeCandidate>,
        rightColumnCandidates: MutableList<NodeCandidate>,
        bottomTabCandidates: MutableList<IgNavTabCandidate>,
        exactLikeFound: BooleanArray,
        exactCommentFound: BooleanArray,
        exactShareFound: BooleanArray,
        hasVisibleEditText: BooleanArray,
        hasExcludedId: BooleanArray,
        hasVisibleClipsPager: BooleanArray,
        bestPagerArea: FloatArray,
        bestPagerWFrac: FloatArray,
        bestPagerHFrac: FloatArray,
        hasCommentThreadEditText: BooleanArray,
        hasAdLabel: BooleanArray,
        adMatchedLabel: Array<String>,
        nodesVisitedCount: IntArray
    ) {
        val queue = ArrayDeque<IgBfsQueueNode>()
        queue.addLast(IgBfsQueueNode(node = root, depth = 0, isRoot = true))

        try {
            while (queue.isNotEmpty() && nodesVisitedCount[0] < OverlayPlayerConfig.NODE_BUDGET) {
                val item = queue.removeFirst()
                val node = item.node
                try {
                    nodesVisitedCount[0]++

                    val isVisible = try { node.isVisibleToUser } catch (_: Exception) { false }
                    val cls = try { node.className?.toString() ?: "" } catch (_: Exception) { "" }
                    val viewId = try { node.viewIdResourceName ?: "" } catch (_: Exception) { "" }

                    if (viewId == InstagramReelsConfig.COMMENT_THREAD_EDITTEXT_ID) {
                        hasCommentThreadEditText[0] = true
                    }

                    if (isVisible) {
                        if (viewId.isNotEmpty() && viewId in InstagramReelsConfig.EXCLUDED_SCREEN_VIEW_IDS) {
                            hasExcludedId[0] = true
                            break
                        }
                        if (cls.contains("EditText", ignoreCase = true)) {
                            hasVisibleEditText[0] = true
                            if (InstagramReelsConfig.EXCLUDE_IF_EDIT_TEXT_VISIBLE) {
                                break
                            }
                        }

                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        val w = rect.width()
                        val h = rect.height()

                        if (w > 0 && h > 0 && rect.right > 0 && rect.bottom > 0 && rect.left < screenW && rect.top < screenH) {
                            if (viewId == InstagramReelsConfig.REELS_PAGER_ID) {
                                hasVisibleClipsPager[0] = true
                                val clippedWFrac = (rect.right.coerceIn(0, screenW) - rect.left.coerceIn(0, screenW)).toFloat() / screenW
                                val clippedHFrac = (rect.bottom.coerceIn(0, screenH) - rect.top.coerceIn(0, screenH)).toFloat() / screenH
                                val area = clippedWFrac * clippedHFrac
                                if (area > bestPagerArea[0]) {
                                    bestPagerArea[0] = area
                                    bestPagerWFrac[0] = clippedWFrac
                                    bestPagerHFrac[0] = clippedHFrac
                                }
                            }
                            val leftFrac = rect.left.toFloat() / screenW
                            val topFrac = rect.top.toFloat() / screenH
                            val rightFrac = rect.right.toFloat() / screenW
                            val bottomFrac = rect.bottom.toFloat() / screenH
                            val widthFrac = w.toFloat() / screenW
                            val heightFrac = h.toFloat() / screenH
                            val centerXFrac = (leftFrac + rightFrac) * 0.5f
                            val centerYFrac = (topFrac + bottomFrac) * 0.5f
                            val clickable = try { node.isClickable } catch (_: Exception) { false }
                            val selected = try { node.isSelected } catch (_: Exception) { false }
                            val text = try { node.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                            val desc = try { node.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                            val tol = InstagramReelsConfig.POSITION_TOLERANCE

                            val completelyOnScreen = rect.left >= 0 && rect.top >= 0 &&
                                rect.right <= screenW && rect.bottom <= screenH
                            if (!hasAdLabel[0] &&
                                completelyOnScreen &&
                                leftFrac < 0.75f &&
                                topFrac >= 0.50f &&
                                bottomFrac <= 0.96f &&
                                viewId != InstagramReelsConfig.CAPTION_VIEW_ID &&
                                viewId != InstagramReelsConfig.USERNAME_VIEW_ID
                            ) {
                                val matchedAd = AdLabels.matchAdLabel(text, desc)
                                if (matchedAd != null) {
                                    hasAdLabel[0] = true
                                    adMatchedLabel[0] = matchedAd
                                }
                            }
                            if (completelyOnScreen && topFrac >= InstagramReelsConfig.BOTTOM_BAR_MIN_TOP_FRAC) {
                                val navLabel = desc.ifEmpty { text }
                                if ((clickable || selected) && navLabel.isNotEmpty()) {
                                    bottomTabCandidates.add(
                                        IgNavTabCandidate(
                                            leftFrac = leftFrac,
                                            centerYFrac = centerYFrac,
                                            isSelected = selected,
                                            label = navLabel
                                        )
                                    )
                                }
                            }

                            val candidate = NodeCandidate(
                                rect = rect,
                                leftFrac = leftFrac,
                                topFrac = topFrac,
                                rightFrac = rightFrac,
                                bottomFrac = bottomFrac,
                                centerXFrac = centerXFrac,
                                centerYFrac = centerYFrac,
                                widthFrac = widthFrac,
                                heightFrac = heightFrac,
                                viewId = viewId,
                                className = cls,
                                text = text
                            )

                            val inProfileZone = leftFrac >= (InstagramReelsConfig.PROFILE_ICON_MIN_X - tol) &&
                                    rightFrac <= (InstagramReelsConfig.PROFILE_ICON_MAX_X + tol) &&
                                    topFrac >= (InstagramReelsConfig.PROFILE_ICON_MIN_Y - tol) &&
                                    bottomFrac <= (InstagramReelsConfig.PROFILE_ICON_MAX_Y + tol) &&
                                    widthFrac <= InstagramReelsConfig.PROFILE_ICON_MAX_WIDTH_FRAC &&
                                    heightFrac <= InstagramReelsConfig.PROFILE_ICON_MAX_HEIGHT_FRAC

                            if (inProfileZone) {
                                val matchedProfile = if (InstagramReelsConfig.PROFILE_ICON_VIEW_ID.isNotEmpty()) {
                                    viewId == InstagramReelsConfig.PROFILE_ICON_VIEW_ID
                                } else {
                                    text.isEmpty() && (clickable ||
                                            cls.contains("ImageView", ignoreCase = true) ||
                                            cls.contains("ImageButton", ignoreCase = true))
                                }
                                if (matchedProfile) {
                                    profileCandidates.add(candidate)
                                }
                            }

                            val inUsernameZone = leftFrac >= (InstagramReelsConfig.USERNAME_MIN_X - tol) &&
                                    rightFrac <= (InstagramReelsConfig.USERNAME_MAX_X + tol) &&
                                    topFrac >= (InstagramReelsConfig.USERNAME_MIN_Y - tol) &&
                                    bottomFrac <= (InstagramReelsConfig.USERNAME_MAX_Y + tol)

                            if (inUsernameZone) {
                                val resolvedUserText = text.ifEmpty { desc }
                                if (InstagramReelsConfig.USERNAME_VIEW_ID.isNotEmpty()) {
                                    if (viewId == InstagramReelsConfig.USERNAME_VIEW_ID && resolvedUserText.isNotEmpty()) {
                                        usernameCandidates.add(candidate.copy(text = resolvedUserText))
                                    }
                                } else if (resolvedUserText.isNotEmpty() && isLikelyUsernameText(resolvedUserText)) {
                                    usernameCandidates.add(candidate.copy(text = resolvedUserText))
                                }
                            }

                            val inCaptionZone = leftFrac >= (InstagramReelsConfig.CAPTION_MIN_X - tol) &&
                                    rightFrac <= (InstagramReelsConfig.CAPTION_MAX_X + tol) &&
                                    topFrac >= (InstagramReelsConfig.CAPTION_MIN_Y - tol) &&
                                    bottomFrac <= (InstagramReelsConfig.CAPTION_MAX_Y + tol)

                            if (inCaptionZone) {
                                if (InstagramReelsConfig.CAPTION_VIEW_ID.isNotEmpty()) {
                                    if (viewId == InstagramReelsConfig.CAPTION_VIEW_ID) {
                                        val captionText = text.ifEmpty {
                                            desc.ifEmpty { extractFirstDescendantTextOrDesc(node) }
                                        }
                                        captionCandidates.add(candidate.copy(text = captionText))
                                    }
                                } else {
                                    val resolvedCaption = text.ifEmpty { desc }
                                    if (resolvedCaption.isNotEmpty() && !isMetricOrButtonText(resolvedCaption)) {
                                        captionCandidates.add(candidate.copy(text = resolvedCaption))
                                    }
                                }
                            }

                            val inRightColumnZone = leftFrac >= (InstagramReelsConfig.RIGHT_COL_MIN_X - tol) &&
                                    rightFrac <= (InstagramReelsConfig.RIGHT_COL_MAX_X + tol) &&
                                    topFrac >= (InstagramReelsConfig.RIGHT_COL_MIN_Y - tol) &&
                                    bottomFrac <= (InstagramReelsConfig.RIGHT_COL_MAX_Y + tol) &&
                                    widthFrac <= InstagramReelsConfig.RIGHT_COL_MAX_BTN_WIDTH_FRAC

                            if (inRightColumnZone) {
                                if (InstagramReelsConfig.LIKE_BUTTON_VIEW_ID.isNotEmpty() &&
                                    viewId == InstagramReelsConfig.LIKE_BUTTON_VIEW_ID
                                ) {
                                    exactLikeFound[0] = true
                                }
                                if (InstagramReelsConfig.COMMENT_BUTTON_VIEW_ID.isNotEmpty() &&
                                    viewId == InstagramReelsConfig.COMMENT_BUTTON_VIEW_ID
                                ) {
                                    exactCommentFound[0] = true
                                }
                                if (InstagramReelsConfig.SHARE_BUTTON_VIEW_ID.isNotEmpty() &&
                                    viewId == InstagramReelsConfig.SHARE_BUTTON_VIEW_ID
                                ) {
                                    exactShareFound[0] = true
                                }

                                val isActionControl = clickable ||
                                        cls.contains("ImageView", ignoreCase = true) ||
                                        cls.contains("ImageButton", ignoreCase = true) ||
                                        cls.contains("Button", ignoreCase = true)
                                if (isActionControl) {
                                    rightColumnCandidates.add(candidate)
                                }
                            }
                        }
                    }

                    if (item.depth < OverlayPlayerConfig.MAX_DEPTH) {
                        val childCount = try { node.childCount } catch (_: Exception) { 0 }
                        for (i in 0 until childCount) {
                            if (nodesVisitedCount[0] + queue.size >= OverlayPlayerConfig.NODE_BUDGET) break
                            val child = try { node.getChild(i) } catch (_: Exception) { null }
                            if (child != null) {
                                queue.addLast(IgBfsQueueNode(node = child, depth = item.depth + 1, isRoot = false))
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Ignore individual node exceptions to continue traversal safely
                } finally {
                    if (!item.isRoot) {
                        safeRecycle(node)
                    }
                }
            }
        } finally {
            while (queue.isNotEmpty()) {
                val leftover = queue.removeFirst()
                if (!leftover.isRoot) {
                    safeRecycle(leftover.node)
                }
            }
        }
    }

    /**
     * Bounded BFS over descendants of clips_caption_component returning the first non-empty
     * text or contentDescription found.
     */
    private fun extractFirstDescendantTextOrDesc(rootNode: AccessibilityNodeInfo): String {
        val queue = ArrayDeque<IgBfsQueueNode>()
        queue.addLast(IgBfsQueueNode(node = rootNode, depth = 0, isRoot = true))
        var visited = 0
        try {
            while (queue.isNotEmpty() && visited < 24) {
                val item = queue.removeFirst()
                val n = item.node
                try {
                    visited++
                    if (!item.isRoot) {
                        val childText = try { n.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                        if (childText.isNotEmpty()) return childText
                        val childDesc = try { n.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                        if (childDesc.isNotEmpty()) return childDesc
                    }
                    if (item.depth < 4) {
                        val childCount = try { n.childCount } catch (_: Exception) { 0 }
                        for (i in 0 until childCount) {
                            if (visited + queue.size >= 24) break
                            val child = try { n.getChild(i) } catch (_: Exception) { null }
                            if (child != null) {
                                queue.addLast(IgBfsQueueNode(node = child, depth = item.depth + 1, isRoot = false))
                            }
                        }
                    }
                } finally {
                    if (!item.isRoot) {
                        safeRecycle(n)
                    }
                }
            }
        } finally {
            while (queue.isNotEmpty()) {
                val leftover = queue.removeFirst()
                if (!leftover.isRoot) {
                    safeRecycle(leftover.node)
                }
            }
        }
        return ""
    }

    private fun evaluateRightActionColumn(
        candidates: List<NodeCandidate>,
        exactLikeFound: Boolean,
        exactCommentFound: Boolean,
        exactShareFound: Boolean
    ): Boolean {
        val usingExactIds = InstagramReelsConfig.LIKE_BUTTON_VIEW_ID.isNotEmpty() &&
                InstagramReelsConfig.COMMENT_BUTTON_VIEW_ID.isNotEmpty() &&
                InstagramReelsConfig.SHARE_BUTTON_VIEW_ID.isNotEmpty()

        if (usingExactIds) {
            return exactLikeFound && exactCommentFound && exactShareFound
        }

        if (candidates.size < InstagramReelsConfig.RIGHT_COL_MIN_BUTTONS) return false

        // Deduplicate nested views at the same Y slot into distinct vertical buttons
        val sortedByY = candidates.sortedBy { it.centerYFrac }
        val distinctVerticalSlots = ArrayList<NodeCandidate>()
        for (c in sortedByY) {
            val prev = distinctVerticalSlots.lastOrNull()
            if (prev == null || (c.centerYFrac - prev.centerYFrac) >= InstagramReelsConfig.RIGHT_COL_MIN_Y_GAP_FRAC) {
                distinctVerticalSlots.add(c)
            }
        }

        if (distinctVerticalSlots.size < InstagramReelsConfig.RIGHT_COL_MIN_BUTTONS) return false

        // Confirm buttons form a true vertical column (aligned X, meaningful vertical span)
        val minY = distinctVerticalSlots.first().centerYFrac
        val maxY = distinctVerticalSlots.last().centerYFrac
        val verticalSpan = maxY - minY
        if (verticalSpan < InstagramReelsConfig.RIGHT_COL_MIN_VERTICAL_SPAN_FRAC) return false

        val minX = distinctVerticalSlots.minOf { it.centerXFrac }
        val maxX = distinctVerticalSlots.maxOf { it.centerXFrac }
        val xSpread = maxX - minX
        return xSpread <= InstagramReelsConfig.RIGHT_COL_MAX_X_SPREAD_FRAC
    }

    private fun selectCaptionCandidate(
        captionCandidates: List<NodeCandidate>,
        primaryUserNode: NodeCandidate?
    ): NodeCandidate? {
        if (InstagramReelsConfig.CAPTION_VIEW_ID.isNotEmpty()) {
            val byId = captionCandidates.filter { it.viewId == InstagramReelsConfig.CAPTION_VIEW_ID }
            if (byId.isEmpty()) return null
            val userBottom = primaryUserNode?.bottomFrac
            return if (userBottom != null) {
                byId.firstOrNull { it.topFrac >= userBottom - 0.02f } ?: byId.first()
            } else {
                byId.first()
            }
        }
        val userBottom = primaryUserNode?.bottomFrac ?: InstagramReelsConfig.USERNAME_MIN_Y
        val userText = primaryUserNode?.text ?: ""
        return captionCandidates
            .filter { c ->
                c.text != userText && c.topFrac >= userBottom - 0.01f
            }
            .minByOrNull { it.topFrac }
    }

    private fun isLikelyUsernameText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length !in 2..35) return false
        if (isMetricOrButtonText(trimmed)) return false
        // Instagram usernames have no whitespace (unless trailing badge/separator)
        val handle = trimmed.removePrefix("@").substringBefore(" ")
        if (handle.length !in 2..30) return false
        return handle.matches(Regex("""^[A-Za-z0-9._]+$"""))
    }

    private fun isMetricOrButtonText(text: String): Boolean {
        val clean = text.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return true
        // Exclude pure counts (like counts, comment counts, share counts, timestamps)
        if (clean.matches(Regex("""^[\d,.]+\s*[kmb]?$"""))) return true
        if (isTimestamp(clean)) return true
        // Exclude transient interactive labels that change without switching reels
        return clean == "follow" ||
                clean == "following" ||
                clean == "requested" ||
                clean == "more" ||
                clean == "less" ||
                clean == "… more" ||
                clean == "... more" ||
                clean == "reels" ||
                AdLabels.matchAdLabel(text, "") != null
    }

    private fun normalizeUsername(raw: String): String {
        return raw.trim()
            .removePrefix("@")
            .substringBefore(" ")
            .lowercase(Locale.US)
    }

    private fun normalizeCaptionPrefix(raw: String): String {
        val stripped = raw.trim()
            .replace(Regex("""\s+"""), " ")
            .removeSuffix("... more")
            .removeSuffix("… more")
            .removeSuffix(" more")
            .removeSuffix(" less")
            .trim()
            .lowercase(Locale.US)
        return stripped.take(InstagramReelsConfig.CAPTION_PREFIX_LENGTH)
    }

    // =========================================================================
    // STEP 2B, 2C, 2D, 2E: REELS STATE MACHINE & COUNTING ENGINE
    // =========================================================================

    private fun handleInstagramScrollEvent(scroll: ScrollEventData, snapshot: ReelsLayoutSnapshot) {
        val eventClass = scroll.eventClass.ifEmpty { "null" }
        val sourceViewId = scroll.sourceViewId
        val deltaY = scroll.scrollDeltaY

        val rejectReason: String? = when {
            snapshot.hasExcludedScreenId -> "excluded screen visible (comments/home feed)"
            InstagramReelsConfig.EXCLUDE_IF_EDIT_TEXT_VISIBLE && snapshot.hasVisibleEditText ->
                "EditText visible (input sheet)"
            !isRealScrollContainer(eventClass, sourceViewId) -> "not Reels pager/scroll container"
            !isVerticalScroll(scroll) -> "non-vertical scroll"
            reelsState != ReelsState.ACTIVE -> "reelsState is INACTIVE"
            else -> null
        }

        val accepted = rejectReason == null
        val detail = rejectReason ?: "swipe recorded (scroll event)"
        logReelCount(
            "scroll: class=$eventClass | sourceId=${sourceViewId.ifEmpty { "null" }} | scrollDeltaY=$deltaY | reelsState=$reelsState | accepted=$accepted ($detail)"
        )

        if (!accepted) return

        val now = scroll.timestampMs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && deltaY < 0) {
            logReelCount(
                "backward swipe detected (platform=instagram, scrollDeltaY=$deltaY, useForSkip=${InstagramReelsConfig.USE_SCROLL_DIRECTION_FOR_SKIP})"
            )
        }
        // Valid vertical scroll detected inside active Reels (no touch-interaction events required)
        lastFingerSwipeScrollTimeMs = now
        hasUnconsumedFingerSwipe = true
        updateLastScrollTime()

        // Keep existing Daily Limit Enforcement behavior
        if (cachedDailyProtectionEnabled && cachedTodayTotal >= cachedDailyGoal) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            showLimitReachedToast(InstagramReelsConfig.PACKAGE_NAME)
        }
    }

    private fun isVerticalScroll(scroll: ScrollEventData): Boolean {
        val scrollX = scroll.scrollX
        val scrollY = scroll.scrollY
        val fromIdx = scroll.fromIndex
        val toIdx = scroll.toIndex

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dx = abs(scroll.scrollDeltaX)
            val dy = abs(scroll.scrollDeltaY)
            if (dx > 0 || dy > 0) {
                lastScrollEventX = scrollX
                lastScrollEventY = scrollY
                lastScrollFromIndex = fromIdx
                lastScrollToIndex = toIdx
                return dy > dx
            }
        }

        // Pre-API 30 (or API 30+ containers that emit 0 deltas): use fromIndex/toIndex/scrollY changes if available, otherwise accept.
        val deltaY = if (scrollY >= 0 && lastScrollEventY >= 0) abs(scrollY - lastScrollEventY) else 0
        val deltaX = if (scrollX >= 0 && lastScrollEventX >= 0) abs(scrollX - lastScrollEventX) else 0
        val indexChanged = (fromIdx >= 0 && lastScrollFromIndex >= 0 && fromIdx != lastScrollFromIndex) ||
                (toIdx >= 0 && lastScrollToIndex >= 0 && toIdx != lastScrollToIndex)

        lastScrollEventX = scrollX
        lastScrollEventY = scrollY
        lastScrollFromIndex = fromIdx
        lastScrollToIndex = toIdx

        if (deltaX > 0 && deltaX >= deltaY && !indexChanged) {
            return false
        }
        return true
    }

    private fun isRealScrollContainer(eventClass: String, sourceViewId: String): Boolean {
        if (InstagramReelsConfig.REELS_PAGER_ID.isNotEmpty() &&
            sourceViewId == InstagramReelsConfig.REELS_PAGER_ID
        ) {
            return true
        }

        // If source ID is empty or different, also accept ViewPager / RecyclerView while Reels is ACTIVE
        val isPagerOrRecycler = eventClass.contains("ViewPager", ignoreCase = true) ||
                eventClass.contains("RecyclerView", ignoreCase = true)
        if (reelsState == ReelsState.ACTIVE && isPagerOrRecycler) {
            return true
        }

        return false
    }

    private fun processReelsStateMachine(snapshot: ReelsLayoutSnapshot, now: Long) {
        if (snapshot.isReelsLayout) {
            reelsMissingSinceMs = null

            when (reelsState) {
                ReelsState.INACTIVE -> {
                    val presentSince = reelsPresentSinceMs
                    if (presentSince == null) {
                        reelsPresentSinceMs = now
                    } else if (now - presentSince >= InstagramReelsConfig.ACTIVE_DEBOUNCE_MS) {
                        transitionToActive(snapshot)
                    }
                }
                ReelsState.ACTIVE -> {
                    handleActiveSnapshot(snapshot, now)
                }
            }
        } else {
            handleLayoutMissing(now, snapshot.debugReason)
        }
    }

    private fun handleLayoutMissing(now: Long, reason: String) {
        reelsPresentSinceMs = null
        pendingIdentityCandidate = null
        pendingIdentitySinceMs = 0L

        if (reelsState == ReelsState.ACTIVE) {
            val missingSince = reelsMissingSinceMs
            if (missingSince == null) {
                reelsMissingSinceMs = now
            } else if (now - missingSince >= InstagramReelsConfig.INACTIVE_DEBOUNCE_MS) {
                transitionToInactive(reason)
            }
        }
    }

    private fun transitionToActive(snapshot: ReelsLayoutSnapshot) {
        val now = System.currentTimeMillis()
        expireInstaIdentityHistoryIfNeeded(now)
        reelsState = ReelsState.ACTIVE
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        hasUnconsumedFingerSwipe = false
        updateInstaReelsActive(true)
        updateLastScrollTime()
        logReelCount("state INACTIVE -> ACTIVE (identity=${snapshot.identity.normalizedKey()})")

        if (snapshot.isAd) {
            pendingInitialReelCount = false
            lastLoggedSkippedInstaAdKey = "${snapshot.adMatchedLabel}|${snapshot.identity.normalizedKey()}"
            logReelCount("skipped: ad reel (label='${snapshot.adMatchedLabel}', identity=${snapshot.identity.normalizedKey()})")
            return
        }
        lastLoggedSkippedInstaAdKey = null

        if (snapshot.isTransitioning) {
            pendingInitialReelCount = true
            logReelCount("deferred initial count: transition animation in progress")
            return
        }
        if (snapshot.identity.isEmpty) {
            pendingInitialReelCount = true
            logReelCount("skipped: empty identity on INACTIVE -> ACTIVE (waiting for text to load)")
            return
        }

        pendingInitialReelCount = false
        tryCountReel(
            identity = snapshot.identity,
            reason = CountTriggerReason.INACTIVE_TO_ACTIVE,
            isAd = snapshot.isAd,
            adMatchedLabel = snapshot.adMatchedLabel
        )
    }

    private fun transitionToInactive(reason: String) {
        if (reelsState == ReelsState.INACTIVE) return
        reelsState = ReelsState.INACTIVE
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        pendingInitialReelCount = false
        hasUnconsumedFingerSwipe = false
        pendingIdentityCandidate = null
        pendingIdentitySinceMs = 0L
        lastLoggedSkippedInstaAdKey = null
        lastLoggedDuplicateInstaKey = null
        updateInstaReelsActive(false)
        if (_overlayInstaReelsActive.value) {
            hideOverlayForPlatform(
                platform = SocialPlatform.INSTAGRAM,
                reason = "reels UI gone",
                packageName = _currentApp.value.ifEmpty { InstagramReelsConfig.PACKAGE_NAME }
            )
        }
        logReelCount(
            "state ACTIVE -> INACTIVE (reason=$reason; recentIdentitiesPreserved=${instaRecentCountedIdentities.size})"
        )
    }

    private fun handleActiveSnapshot(snapshot: ReelsLayoutSnapshot, now: Long) {
        expireInstaIdentityHistoryIfNeeded(now)

        if (snapshot.isTransitioning) {
            pendingIdentityCandidate = null
            pendingIdentitySinceMs = 0L
            logReelCount("skipped: swipe transition in progress (multiple creators visible)")
            return
        }

        if (snapshot.isAd) {
            pendingIdentityCandidate = null
            pendingIdentitySinceMs = 0L
            pendingInitialReelCount = false
            hasUnconsumedFingerSwipe = false
            val adKey = "${snapshot.adMatchedLabel}|${snapshot.identity.normalizedKey()}"
            if (lastLoggedSkippedInstaAdKey != adKey) {
                lastLoggedSkippedInstaAdKey = adKey
                logReelCount("skipped: ad reel (label='${snapshot.adMatchedLabel}', identity=${snapshot.identity.normalizedKey()})")
            }
            return
        }
        lastLoggedSkippedInstaAdKey = null

        val currentIdentity = snapshot.identity
        if (currentIdentity.isEmpty) {
            return
        }

        // If this identity matches the last counted reel, no new reel to count
        if (lastCountedReelIdentity != null && currentIdentity.normalizedKey() == lastCountedReelIdentity!!.normalizedKey()) {
            pendingIdentityCandidate = null
            pendingIdentitySinceMs = 0L
            lastLoggedDuplicateInstaKey = null
            if (pendingInitialReelCount) {
                pendingInitialReelCount = false
                logReelCount("skipped: same identity (${currentIdentity.normalizedKey()})")
            }
            return
        }

        // Backward-scroll / recent-history duplicate protection (last 5 counted reels)
        if (isDuplicateInRecentInstaIdentities(currentIdentity)) {
            pendingIdentityCandidate = null
            pendingIdentitySinceMs = 0L
            pendingInitialReelCount = false
            hasUnconsumedFingerSwipe = false
            val dupKey = currentIdentity.normalizedKey()
            if (lastLoggedDuplicateInstaKey != dupKey) {
                lastLoggedDuplicateInstaKey = dupKey
                logReelCount("skipped: already counted recently (backward scroll | identity=$dupKey)")
            }
            return
        }
        lastLoggedDuplicateInstaKey = null

        // Candidate identity differs from lastCountedReelIdentity and recent history:
        // Require it to stay stable for IDENTITY_STABILITY_MS (400ms) before counting.
        if (pendingIdentityCandidate != currentIdentity || pendingIdentitySinceMs == 0L) {
            pendingIdentityCandidate = currentIdentity
            pendingIdentitySinceMs = now
            return
        }

        if (now - pendingIdentitySinceMs >= InstagramReelsConfig.IDENTITY_STABILITY_MS) {
            val reason = if (pendingInitialReelCount) {
                CountTriggerReason.INACTIVE_TO_ACTIVE
            } else {
                CountTriggerReason.ACTIVE_SWIPE
            }
            pendingInitialReelCount = false
            pendingIdentityCandidate = null
            pendingIdentitySinceMs = 0L
            tryCountReel(
                identity = currentIdentity,
                reason = reason,
                isAd = snapshot.isAd,
                adMatchedLabel = snapshot.adMatchedLabel
            )
        }
    }

    /**
     * Authoritative Instagram Reels count gate.
     * Enforces ad skip, identity non-emptiness, recent-history duplicate protection,
     * same-creator rules, finger-swipe requirement, and cooldown before delegating to incrementCountForPackage().
     */
    private fun tryCountReel(
        identity: ReelIdentity,
        reason: CountTriggerReason,
        isAd: Boolean = false,
        adMatchedLabel: String = ""
    ) {
        val now = System.currentTimeMillis()
        expireInstaIdentityHistoryIfNeeded(now)

        if (isAd) {
            hasUnconsumedFingerSwipe = false
            logReelCount("skipped: ad reel (label='$adMatchedLabel', identity=${identity.normalizedKey()})")
            return
        }

        // 1. Empty identity check (never count if unreadable)
        if (identity.isEmpty) {
            logReelCount("skipped: empty identity")
            return
        }

        val previous = lastCountedReelIdentity

        // 2. Exact same identity check (returning from comments, other app, or screen off)
        if (previous != null && identity.normalizedKey() == previous.normalizedKey()) {
            logReelCount("skipped: same identity (${identity.normalizedKey()})")
            return
        }

        // 2b. Recent-history duplicate check (backward scroll through up to 5 reels)
        if (isDuplicateInRecentInstaIdentities(identity)) {
            hasUnconsumedFingerSwipe = false
            logReelCount("skipped: already counted recently (backward scroll | identity=${identity.normalizedKey()})")
            return
        }

        val hasValidFingerSwipe = hasUnconsumedFingerSwipe &&
                (now - lastFingerSwipeScrollTimeMs <= InstagramReelsConfig.RECENT_SWIPE_WINDOW_MS)

        // 3. Same creator (consecutive reels from same username):
        //    require caption to change AND a real swipe scroll.
        if (previous != null && identity.username.isNotEmpty() && identity.username == previous.username) {
            val captionChanged = identity.captionPart != previous.captionPart &&
                    (identity.captionPart.isNotEmpty() || previous.captionPart.isNotEmpty())
            if (!captionChanged) {
                logReelCount("skipped: same creator (${identity.username}) with unchanged caption")
                return
            }
            if (!hasValidFingerSwipe) {
                updateLatestInstaCountedIdentity(identity)
                logReelCount("skipped: same creator refinement, identity updated")
                return
            }
        }

        // 4. While ACTIVE, require a real swipe scroll (ignore auto-advance / video loop)
        if (reason == CountTriggerReason.ACTIVE_SWIPE && !hasValidFingerSwipe) {
            logReelCount("skipped: no finger swipe (identity=${identity.normalizedKey()})")
            return
        }

        // 5. Minimum 700ms cooldown since last count
        val elapsedSinceLastCount = now - lastInstagramCountTimeMs
        if (lastInstagramCountTimeMs > 0L && elapsedSinceLastCount < InstagramReelsConfig.COUNT_COOLDOWN_MS) {
            logReelCount("skipped: cooldown (${elapsedSinceLastCount}ms < ${InstagramReelsConfig.COUNT_COOLDOWN_MS}ms)")
            return
        }

        // All checks passed -> count +1!
        recordInstaCountedIdentity(identity)
        lastInstagramCountTimeMs = now
        hasUnconsumedFingerSwipe = false
        updateLastScrollTime()

        logReelCount(
            "counted: new reel (reason=$reason, user=${identity.username}, caption='${identity.captionPart}')"
        )
        incrementCountForPackage(InstagramReelsConfig.PACKAGE_NAME)
    }

    private fun expireInstaIdentityHistoryIfNeeded(now: Long) {
        if (lastInstagramCountTimeMs > 0L &&
            now - lastInstagramCountTimeMs >= InstagramReelsConfig.IDENTITY_HISTORY_EXPIRE_MS &&
            (instaRecentCountedIdentities.isNotEmpty() || lastCountedReelIdentity != null)
        ) {
            instaRecentCountedIdentities.clear()
            lastCountedReelIdentity = null
            lastLoggedDuplicateInstaKey = null
        }
    }

    private fun isDuplicateInRecentInstaIdentities(candidate: ReelIdentity): Boolean {
        val candidateKey = candidate.normalizedKey()
        return instaRecentCountedIdentities.any { existing ->
            existing.normalizedKey() == candidateKey
        }
    }

    private fun recordInstaCountedIdentity(identity: ReelIdentity) {
        lastCountedReelIdentity = identity
        val key = identity.normalizedKey()
        val iter = instaRecentCountedIdentities.iterator()
        while (iter.hasNext()) {
            if (iter.next().normalizedKey() == key) {
                iter.remove()
            }
        }
        instaRecentCountedIdentities.addLast(identity)
        while (instaRecentCountedIdentities.size > InstagramReelsConfig.RECENT_IDENTITY_HISTORY_SIZE) {
            instaRecentCountedIdentities.removeFirst()
        }
    }

    private fun updateLatestInstaCountedIdentity(refined: ReelIdentity) {
        lastCountedReelIdentity = refined
        if (instaRecentCountedIdentities.isNotEmpty()) {
            instaRecentCountedIdentities.removeLast()
        }
        instaRecentCountedIdentities.addLast(refined)
    }

    private fun resetReelsRuntimeState(preserveLastCountedIdentity: Boolean) {
        pendingIdentityCandidate = null
        pendingIdentitySinceMs = 0L
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        pendingInitialReelCount = false
        hasUnconsumedFingerSwipe = false
        lastLoggedSkippedInstaAdKey = null
        lastLoggedDuplicateInstaKey = null
        lastScrollEventY = -1
        lastScrollEventX = -1
        lastScrollFromIndex = -1
        lastScrollToIndex = -1
        if (reelsState != ReelsState.INACTIVE) {
            reelsState = ReelsState.INACTIVE
            updateInstaReelsActive(false)
        }
        if (!preserveLastCountedIdentity) {
            lastCountedReelIdentity = null
            instaRecentCountedIdentities.clear()
        }
    }

    /**
     * Single source of truth for "which application is currently in front".
     * Picks the active/focused TYPE_APPLICATION window from `windows` (fallback: top-most TYPE_APPLICATION).
     * Falls back to `rootInActiveWindow` ONLY when `windows` is null or empty.
     * Throttles `root.refresh()` to at most once per REFRESH_MIN_INTERVAL_MS (~300ms),
     * falling back to the un-refreshed root if refresh() returns false instead of discarding the window.
     * Caller MUST call `safeRecycle(result.root)` when non-null.
     */
    private fun getTopApplicationWindow(allowThrottledRefresh: Boolean = true): TopAppWindow? {
        val windowList = try {
            windows
        } catch (_: Exception) {
            null
        }

        val root: AccessibilityNodeInfo? = if (!windowList.isNullOrEmpty()) {
            val appWindows = windowList.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            if (appWindows.isEmpty()) {
                return null
            }
            val bestWindow = appWindows.maxWithOrNull(
                compareBy<AccessibilityWindowInfo> { it.isActive && it.isFocused }
                    .thenBy { it.isActive }
                    .thenBy { it.isFocused }
                    .thenBy { it.layer }
            ) ?: return null

            try {
                bestWindow.root
            } catch (_: Exception) {
                null
            }
        } else {
            try {
                rootInActiveWindow
            } catch (_: Exception) {
                null
            }
        }

        if (root == null) return null

        val now = System.currentTimeMillis()
        if (allowThrottledRefresh && now - lastRootRefreshTimeMs >= OverlayPlayerConfig.REFRESH_MIN_INTERVAL_MS) {
            lastRootRefreshTimeMs = now
            try {
                root.refresh()
            } catch (_: Exception) {
                // Fall back to un-refreshed root instead of discarding the window
            }
        }

        val pkg = try {
            root.packageName?.toString() ?: ""
        } catch (_: Exception) {
            ""
        }
        if (pkg.isEmpty()) {
            safeRecycle(root)
            return null
        }
        return TopAppWindow(packageName = pkg, root = root)
    }

    private fun getTopApplicationPackageName(): String {
        val topWindow = getTopApplicationWindow(allowThrottledRefresh = false) ?: return ""
        return try {
            topWindow.packageName
        } finally {
            safeRecycle(topWindow.root)
        }
    }

    private fun getScreenDimensions(): Pair<Int, Int> {
        return try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = wm.currentWindowMetrics.bounds
                Pair(bounds.width(), bounds.height())
            } else {
                val dm = resources.displayMetrics
                Pair(dm.widthPixels, dm.heightPixels)
            }
        } catch (_: Exception) {
            val dm = resources.displayMetrics
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun safeRecycle(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            @Suppress("DEPRECATION")
            node.recycle()
        } catch (_: Exception) {
            // Ignore already recycled exceptions
        }
    }

    // =========================================================================
    // OVERLAY GUARD, VERIFY MODE & TOP-WINDOW HELPERS
    // =========================================================================

    private val homePackages: Set<String> by lazy {
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            val queried = packageManager.queryIntentActivities(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
            buildSet {
                if (!resolved.isNullOrEmpty() && resolved != "android") add(resolved)
                addAll(queried.filter { it != "android" })
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    /** Home screen / launcher / Recents screen. */
    private fun isHomeOrRecentsPackage(pkg: String): Boolean =
        pkg in homePackages ||
                pkg.contains("launcher", ignoreCase = true) ||
                pkg.contains("quickstep", ignoreCase = true) ||
                pkg.contains("trebuchet", ignoreCase = true)

    private fun isInputMethodPackage(pkg: String): Boolean =
        pkg.contains("inputmethod", ignoreCase = true)

    /** Permission & share dialogs that appear as TYPE_APPLICATION without leaving the host app. */
    private fun isTransientAppDialogPackage(pkg: String): Boolean =
        pkg == "android" ||
                pkg.contains("permissioncontroller", ignoreCase = true) ||
                pkg.contains("intentresolver", ignoreCase = true) ||
                pkg.contains("chooser", ignoreCase = true) ||
                pkg.startsWith("com.google.android.gms")

    /** Keyboard, notification shade, permission & share dialogs: not "leaving the app" for event fallback. */
    private fun isTransientOverlayPackage(pkg: String): Boolean =
        isTransientAppDialogPackage(pkg) ||
                isInputMethodPackage(pkg) ||
                pkg.contains("systemui", ignoreCase = true)

    private fun isSupportedSocialPackage(pkg: String): Boolean =
        pkg.contains("instagram", ignoreCase = true) ||
                pkg.contains("youtube", ignoreCase = true) ||
                FacebookReelsConfig.isSupportedFacebookPackage(pkg)

    private fun isTargetSocialAppPackage(pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        val lower = pkg.lowercase(Locale.US)
        return lower == InstagramReelsConfig.PACKAGE_NAME ||
            lower == YouTubeShortsConfig.PACKAGE_NAME ||
            lower == FacebookReelsConfig.PACKAGE_MAIN ||
            lower == FacebookReelsConfig.PACKAGE_LITE
    }

    private fun markTargetAppOpenedTodayIfNeeded() {
        val nowMs = System.currentTimeMillis()
        val istDayNumber = (nowMs + 19_800_000L) / 86_400_000L
        if (lastMarkedActiveIstDayNumber == istDayNumber) return
        lastMarkedActiveIstDayNumber = istDayNumber

        serviceScope.launch(Dispatchers.IO) {
            try {
                val app = applicationContext as ScrollApplication
                val todayIst = com.example.leaderboard.LeaderboardSyncManager.currentIstDateString(nowMs)
                app.preferencesManager.setLastTrackingActiveDay(todayIst)
                app.preferencesManager.setLastLeaderboardActivityMs(nowMs)
                app.leaderboardSyncManager.onTargetAppOpenedToday(todayIst)
            } catch (_: Exception) {
            }
        }
    }

    private fun platformOf(pkg: String): SocialPlatform? = when {
        pkg.contains("instagram", ignoreCase = true) -> SocialPlatform.INSTAGRAM
        pkg.contains("youtube", ignoreCase = true) -> SocialPlatform.YOUTUBE
        FacebookReelsConfig.isSupportedFacebookPackage(pkg) -> SocialPlatform.FACEBOOK
        else -> null
    }

    private fun hasAnyVisibleOverlay(): Boolean =
        _overlayInstaReelsActive.value ||
                _overlayYtShortsActive.value ||
                _overlayFbReelsActive.value

    private fun currentVisibleOverlayPlatform(): SocialPlatform? = when {
        _overlayInstaReelsActive.value -> SocialPlatform.INSTAGRAM
        _overlayYtShortsActive.value -> SocialPlatform.YOUTUBE
        _overlayFbReelsActive.value -> SocialPlatform.FACEBOOK
        else -> null
    }

    private fun currentPendingShowPlatform(): SocialPlatform? = when {
        instaOverlayPresentSinceMs != null -> SocialPlatform.INSTAGRAM
        ytOverlayPresentSinceMs != null -> SocialPlatform.YOUTUBE
        fbOverlayPresentSinceMs != null -> SocialPlatform.FACEBOOK
        else -> null
    }

    private fun setOverlayActiveForPlatform(platform: SocialPlatform, active: Boolean) {
        when (platform) {
            SocialPlatform.INSTAGRAM -> if (_overlayInstaReelsActive.value != active) updateOverlayInstaReelsActive(active)
            SocialPlatform.YOUTUBE -> if (_overlayYtShortsActive.value != active) updateOverlayYtShortsActive(active)
            SocialPlatform.FACEBOOK -> if (_overlayFbReelsActive.value != active) updateOverlayFbReelsActive(active)
        }
        lastOverlayVisibilityChangeMs = System.currentTimeMillis()
    }

    private fun isSameSupportedPlatform(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return when {
            a.contains("instagram", ignoreCase = true) && b.contains("instagram", ignoreCase = true) -> true
            a.contains("youtube", ignoreCase = true) && b.contains("youtube", ignoreCase = true) -> true
            FacebookReelsConfig.isSupportedFacebookPackage(a) && FacebookReelsConfig.isSupportedFacebookPackage(b) -> true
            else -> false
        }
    }

    private fun logOverlayGuard(
        action: String,
        reason: String,
        packageName: String,
        ms: Long,
        debugMetrics: String = ""
    ) {
        val pkgLabel = packageName.ifEmpty { "none" }
        val metricsSuffix = if (debugMetrics.isNotEmpty()) " | $debugMetrics" else ""
        val msg = "$action | reason=$reason | pkg=$pkgLabel | ms=$ms$metricsSuffix"
        Log.d(TAG_OVERLAY_GUARD, msg)
        logReelCount("OverlayGuard: $msg")
    }

    private fun hideAllOverlays(
        reason: String,
        elapsedMs: Long = 0L,
        packageName: String = _currentApp.value,
        debugMetrics: String = ""
    ) {
        val wasVisible = hasAnyVisibleOverlay()
        overlayGuardNullTicks = 0
        overlayGuardFirstNullMs = 0L
        resetInstaOverlayTracking()
        resetYtOverlayTracking()
        resetFbOverlayTracking()
        lastOverlayVisibilityChangeMs = System.currentTimeMillis()
        if (wasVisible) {
            logOverlayGuard(
                action = "hide",
                reason = reason,
                packageName = packageName,
                ms = elapsedMs,
                debugMetrics = debugMetrics
            )
        }
    }

    private fun hideOverlayForPlatform(
        platform: SocialPlatform,
        reason: String,
        packageName: String,
        elapsedMs: Long = 0L,
        debugMetrics: String = ""
    ) {
        val wasVisible = when (platform) {
            SocialPlatform.INSTAGRAM -> _overlayInstaReelsActive.value
            SocialPlatform.YOUTUBE -> _overlayYtShortsActive.value
            SocialPlatform.FACEBOOK -> _overlayFbReelsActive.value
        }
        when (platform) {
            SocialPlatform.INSTAGRAM -> resetInstaOverlayTracking()
            SocialPlatform.YOUTUBE -> resetYtOverlayTracking()
            SocialPlatform.FACEBOOK -> resetFbOverlayTracking()
        }
        if (!hasAnyVisibleOverlay()) {
            overlayGuardNullTicks = 0
            overlayGuardFirstNullMs = 0L
        }
        lastOverlayVisibilityChangeMs = System.currentTimeMillis()
        if (wasVisible) {
            logOverlayGuard(
                action = "hide",
                reason = reason,
                packageName = packageName,
                ms = elapsedMs,
                debugMetrics = debugMetrics
            )
        }
    }

    private fun resetInstaOverlayTracking() {
        instaOverlayPresentSinceMs = null
        if (_overlayInstaReelsActive.value) {
            updateOverlayInstaReelsActive(false)
            lastOverlayVisibilityChangeMs = System.currentTimeMillis()
        }
    }

    private fun resetYtOverlayTracking() {
        ytOverlayPresentSinceMs = null
        if (_overlayYtShortsActive.value) {
            updateOverlayYtShortsActive(false)
            lastOverlayVisibilityChangeMs = System.currentTimeMillis()
        }
    }

    private fun resetFbOverlayTracking() {
        fbOverlayPresentSinceMs = null
        if (_overlayFbReelsActive.value) {
            updateOverlayFbReelsActive(false)
            lastOverlayVisibilityChangeMs = System.currentTimeMillis()
        }
    }

    private fun showOverlayFromStableDetector(
        platform: SocialPlatform,
        packageName: String,
        debugMetrics: String = ""
    ) {
        if (platformOf(packageName) != platform) return
        val wasAlreadyVisible = when (platform) {
            SocialPlatform.INSTAGRAM -> _overlayInstaReelsActive.value
            SocialPlatform.YOUTUBE -> _overlayYtShortsActive.value
            SocialPlatform.FACEBOOK -> _overlayFbReelsActive.value
        }
        if (wasAlreadyVisible) return

        setOverlayActiveForPlatform(platform, true)
        overlayGuardNullTicks = 0
        overlayGuardFirstNullMs = 0L
        ensureDetectionLoopRunning()
        detectWakeChannel.trySend(Unit)
        logOverlayGuard(
            action = "show",
            reason = "reels_stable",
            packageName = packageName,
            ms = OverlayPlayerConfig.OVERLAY_SHOW_STABLE_MS,
            debugMetrics = debugMetrics
        )
    }

    private fun enforceFocusModeIfNeeded(platform: SocialPlatform): Boolean {
        if (!cachedFocusModeEnabled) return false
        val now = System.currentTimeMillis()
        if (now - lastFocusBlockTimeMs >= FOCUS_BLOCK_THROTTLE_MS) {
            lastFocusBlockTimeMs = now
            logReelCount("FocusMode: block (platform=${platform.logName})")
            performGlobalAction(GLOBAL_ACTION_HOME)
            val blockMsg = com.example.utils.FocusModeMessages.PILL_BLOCK_MESSAGE
            if (ScrollForegroundService.isRunning()) {
                _focusBlockEvent.tryEmit(blockMsg)
            } else {
                android.widget.Toast.makeText(
                    applicationContext,
                    blockMsg,
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
        when (platform) {
            SocialPlatform.INSTAGRAM -> {
                resetInstaOverlayTracking()
                resetReelsRuntimeState(preserveLastCountedIdentity = true)
            }
            SocialPlatform.YOUTUBE -> {
                resetYtOverlayTracking()
                resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "focus_mode_block")
                updateYtShortsActive(false)
            }
            SocialPlatform.FACEBOOK -> {
                resetFbOverlayTracking()
                resetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "focus_mode_block")
            }
        }
        return true
    }

    private fun updateInstaOverlayOnSnapshot(
        isMatched: Boolean,
        isScrollEvent: Boolean,
        hasLargePlayerContainer: Boolean,
        packageName: String,
        debugMetrics: String,
        missReason: String,
        now: Long
    ): Boolean {
        if (isMatched) {
            if (enforceFocusModeIfNeeded(SocialPlatform.INSTAGRAM)) {
                return true
            }
            if (_overlayInstaReelsActive.value) {
                instaOverlayPresentSinceMs = null
                return false
            }
            if (platformOf(packageName) != SocialPlatform.INSTAGRAM) {
                instaOverlayPresentSinceMs = null
                return false
            }
            val presentSince = instaOverlayPresentSinceMs
            if (presentSince == null) {
                instaOverlayPresentSinceMs = now
            } else if (now - presentSince >= OverlayPlayerConfig.OVERLAY_SHOW_STABLE_MS) {
                instaOverlayPresentSinceMs = null
                showOverlayFromStableDetector(SocialPlatform.INSTAGRAM, packageName, debugMetrics)
            }
        } else {
            instaOverlayPresentSinceMs = null
            if (_overlayInstaReelsActive.value) {
                // Ignore a single mid-swipe frame ONLY while scrolling inside an active full-screen pager
                if (isScrollEvent && hasLargePlayerContainer) return false
                hideOverlayForPlatform(
                    platform = SocialPlatform.INSTAGRAM,
                    reason = missReason,
                    packageName = packageName,
                    debugMetrics = debugMetrics
                )
            }
        }
        return false
    }

    private fun updateYtOverlayOnSnapshot(
        isMatched: Boolean,
        isScrollEvent: Boolean,
        hasLargePlayerContainer: Boolean,
        packageName: String,
        debugMetrics: String,
        missReason: String,
        now: Long
    ): Boolean {
        if (isMatched) {
            if (enforceFocusModeIfNeeded(SocialPlatform.YOUTUBE)) {
                return true
            }
            if (_overlayYtShortsActive.value) {
                ytOverlayPresentSinceMs = null
                return false
            }
            if (platformOf(packageName) != SocialPlatform.YOUTUBE) {
                ytOverlayPresentSinceMs = null
                return false
            }
            val presentSince = ytOverlayPresentSinceMs
            if (presentSince == null) {
                ytOverlayPresentSinceMs = now
            } else if (now - presentSince >= OverlayPlayerConfig.OVERLAY_SHOW_STABLE_MS) {
                ytOverlayPresentSinceMs = null
                showOverlayFromStableDetector(SocialPlatform.YOUTUBE, packageName, debugMetrics)
            }
        } else {
            ytOverlayPresentSinceMs = null
            if (_overlayYtShortsActive.value) {
                // Ignore a single mid-swipe frame ONLY while scrolling inside a full-screen Shorts player
                if (isScrollEvent && hasLargePlayerContainer) return false
                hideOverlayForPlatform(
                    platform = SocialPlatform.YOUTUBE,
                    reason = missReason,
                    packageName = packageName,
                    debugMetrics = debugMetrics
                )
            }
        }
        return false
    }

    private fun updateFbOverlayOnSnapshot(
        isMatched: Boolean,
        isScrollEvent: Boolean,
        hasLargePlayerContainer: Boolean,
        packageName: String,
        debugMetrics: String,
        missReason: String,
        now: Long
    ): Boolean {
        if (isMatched) {
            if (enforceFocusModeIfNeeded(SocialPlatform.FACEBOOK)) {
                return true
            }
            if (_overlayFbReelsActive.value) {
                fbOverlayPresentSinceMs = null
                return false
            }
            if (platformOf(packageName) != SocialPlatform.FACEBOOK) {
                fbOverlayPresentSinceMs = null
                return false
            }
            val presentSince = fbOverlayPresentSinceMs
            if (presentSince == null) {
                fbOverlayPresentSinceMs = now
            } else if (now - presentSince >= OverlayPlayerConfig.OVERLAY_SHOW_STABLE_MS) {
                fbOverlayPresentSinceMs = null
                showOverlayFromStableDetector(SocialPlatform.FACEBOOK, packageName, debugMetrics)
            }
        } else {
            fbOverlayPresentSinceMs = null
            if (_overlayFbReelsActive.value) {
                // Ignore a single mid-swipe frame ONLY while scrolling inside a full-screen Reels container
                if (isScrollEvent && hasLargePlayerContainer) return false
                hideOverlayForPlatform(
                    platform = SocialPlatform.FACEBOOK,
                    reason = missReason,
                    packageName = packageName,
                    debugMetrics = debugMetrics
                )
            }
        }
        return false
    }

    private fun onLeftSupportedApps(pkg: String, reason: String = "other app", elapsedMs: Long = 0L) {
        val logPkg = pkg.ifEmpty { _currentApp.value }
        foregroundHintPkg = ""
        pendingScrollEvents.clear()
        updateCurrentApp(pkg)
        hideAllOverlays(reason = reason, elapsedMs = elapsedMs, packageName = logPkg)
        resetReelsRuntimeState(preserveLastCountedIdentity = true)
        resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$pkg")
        updateYtShortsActive(false)
        resetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$pkg")
    }

    // =========================================================================
    // SINGLE BACKGROUND DETECTION LOOP (Dispatchers.Default.limitedParallelism(1))
    // =========================================================================

    private fun shouldDetectionLoopStayActive(): Boolean {
        if (isServiceDestroyed || !isScreenOn) return false
        return isSupportedSocialPackage(foregroundHintPkg) ||
            isSupportedSocialPackage(_currentApp.value) ||
            hasAnyVisibleOverlay() ||
            reelsState == ReelsState.ACTIVE ||
            ytShortsState == ReelsState.ACTIVE ||
            fbReelsState == ReelsState.ACTIVE ||
            anyShortIntervalTimerActive()
    }

    private fun anyShortIntervalTimerActive(): Boolean {
        return ytPendingCount ||
            fbPendingCount ||
            reelsPresentSinceMs != null ||
            reelsMissingSinceMs != null ||
            pendingIdentityCandidate != null ||
            ytPresentSinceMs != null ||
            ytMissingSinceMs != null ||
            fbPresentSinceMs != null ||
            fbMissingSinceMs != null ||
            instaOverlayPresentSinceMs != null ||
            ytOverlayPresentSinceMs != null ||
            fbOverlayPresentSinceMs != null
    }

    private fun computeNextWaitIntervalMs(now: Long): Long {
        if (anyShortIntervalTimerActive() ||
            (now - lastBurstSignalMs.get() < OverlayPlayerConfig.BURST_DURATION_MS)
        ) {
            return OverlayPlayerConfig.GUARD_INTERVAL_BURST_MS
        }
        if (hasAnyVisibleOverlay() ||
            reelsState == ReelsState.ACTIVE ||
            ytShortsState == ReelsState.ACTIVE ||
            fbReelsState == ReelsState.ACTIVE
        ) {
            return OverlayPlayerConfig.GUARD_INTERVAL_NORMAL_MS
        }
        return Long.MAX_VALUE
    }

    private fun ensureDetectionLoopRunning() {
        if (isServiceDestroyed || !isScreenOn) return
        if (detectionLoopJob?.isActive == true) return

        lateinit var launchedJob: Job
        launchedJob = serviceScope.launch(detectDispatcher) {
            try {
                runDetectionLoop()
            } finally {
                if (detectionLoopJob === launchedJob) {
                    detectionLoopJob = null
                }
            }
        }
        detectionLoopJob = launchedJob
    }

    private fun stopDetectionLoop() {
        detectionLoopJob?.cancel()
        detectionLoopJob = null
        pendingWindowStateChanged.set(false)
        pendingWindowsChanged.set(false)
        pendingContentChanged.set(false)
        pendingScrollEvents.clear()
        perfStatsTracker.resetWindow()
    }

    private suspend fun runDetectionLoop() {
        val failureTimestamps = ArrayDeque<Long>()
        var lastHandledSeq = -1L
        var lastScanTimeMs = 0L
        var lastScannedPkg = ""
        var lastScannedWinId = -1
        var lastScannedChildCount = -1
        var lastFbQuickSig = 0L
        var lastFbQuickSigPkg = ""
        var lastFbFullScanMs = 0L

        while (coroutineContext.isActive && !isServiceDestroyed && isScreenOn) {
            if (!shouldDetectionLoopStayActive()) {
                break
            }

            try {
                val loopNow = System.currentTimeMillis()
                val currentSeq = eventSeq.get()
                val hasPendingBurst = pendingWindowStateChanged.get() ||
                    pendingWindowsChanged.get() ||
                    pendingContentChanged.get() ||
                    !pendingScrollEvents.isEmpty()

                if (currentSeq == lastHandledSeq && !hasPendingBurst) {
                    val waitMs = computeNextWaitIntervalMs(loopNow)
                    if (waitMs == Long.MAX_VALUE) {
                        detectWakeChannel.receive()
                    } else {
                        withTimeoutOrNull(waitMs) {
                            detectWakeChannel.receive()
                        }
                    }
                    if (!coroutineContext.isActive || isServiceDestroyed || !isScreenOn) break
                    if (!shouldDetectionLoopStayActive()) break
                }

                val now = System.currentTimeMillis()
                val latestSeq = eventSeq.get()
                val hasNewEvents = latestSeq != lastHandledSeq
                lastHandledSeq = latestSeq

                val isWinStateChanged = pendingWindowStateChanged.getAndSet(false)
                val isWinChanged = pendingWindowsChanged.getAndSet(false)
                val isContentChanged = pendingContentChanged.getAndSet(false)
                val scrollBatch = drainPendingScrollEvents()

                val isBurst = isWinStateChanged || isWinChanged || scrollBatch.isNotEmpty() ||
                    (now - lastBurstSignalMs.get() < OverlayPlayerConfig.BURST_DURATION_MS)
                val timerActive = anyShortIntervalTimerActive()

                // Coalesce rapid idle content-changed events to <= 10 Hz when not in burst or pending timer
                if (!isBurst && !timerActive && isContentChanged &&
                    now - lastScanTimeMs < OverlayPlayerConfig.GUARD_INTERVAL_BURST_MS
                ) {
                    val remaining = (OverlayPlayerConfig.GUARD_INTERVAL_BURST_MS - (now - lastScanTimeMs))
                        .coerceAtLeast(15L)
                    delay(remaining)
                    if (!coroutineContext.isActive || isServiceDestroyed || !isScreenOn) break
                }

                val evalNow = System.currentTimeMillis()
                val topWindow = getTopApplicationWindow(allowThrottledRefresh = true)
                if (topWindow == null) {
                    withContext(Dispatchers.Main) {
                        applyDetectionPayloadOnMain(
                            DetectionEvalPayload.NullWindow(
                                isWindowStateChanged = isWinStateChanged,
                                now = evalNow
                            )
                        )
                    }
                    continue
                }

                val payload: DetectionEvalPayload? = try {
                    val topPkg = topWindow.packageName
                    if (isTransientAppDialogPackage(topPkg)) {
                        null
                    } else {
                        val platform = platformOf(topPkg)
                        if (platform == null) {
                            lastScannedPkg = ""
                            lastScannedWinId = -1
                            lastScannedChildCount = -1
                            lastFbQuickSig = 0L
                            lastFbFullScanMs = 0L
                            DetectionEvalPayload.ExternalPackage(
                                topPkg = topPkg,
                                isWindowStateChanged = isWinStateChanged,
                                now = evalNow
                            )
                        } else {
                            val winId = try { topWindow.root.windowId } catch (_: Exception) { -1 }
                            val childCount = try { topWindow.root.childCount } catch (_: Exception) { 0 }
                            val inBurstNow = isWinStateChanged || isWinChanged || scrollBatch.isNotEmpty() ||
                                (evalNow - lastBurstSignalMs.get() < OverlayPlayerConfig.BURST_DURATION_MS)

                            val skipUnchangedTick = !hasNewEvents &&
                                !inBurstNow &&
                                !timerActive &&
                                topPkg == lastScannedPkg &&
                                winId == lastScannedWinId &&
                                childCount == lastScannedChildCount &&
                                lastScanTimeMs > 0L &&
                                (evalNow - lastScanTimeMs < 1000L)

                            val skipFbIdleContent = platform == SocialPlatform.FACEBOOK &&
                                !skipUnchangedTick &&
                                isContentChanged &&
                                !inBurstNow &&
                                !timerActive &&
                                topPkg == lastFbQuickSigPkg &&
                                lastFbFullScanMs > 0L &&
                                (evalNow - lastFbFullScanMs < 1000L) &&
                                run {
                                    val sig = FacebookReelsDetector.computeQuickLayoutSignature(topWindow.root)
                                    sig == lastFbQuickSig
                                }

                            if (skipUnchangedTick || skipFbIdleContent) {
                                when (platform) {
                                    SocialPlatform.INSTAGRAM -> DetectionEvalPayload.InstagramFrame(
                                        topPkg = topPkg,
                                        snapshot = null,
                                        scrollEvents = scrollBatch,
                                        isWindowStateChanged = isWinStateChanged,
                                        now = evalNow
                                    )
                                    SocialPlatform.YOUTUBE -> DetectionEvalPayload.YouTubeFrame(
                                        topPkg = topPkg,
                                        snapshot = null,
                                        scrollEvents = scrollBatch,
                                        isWindowStateChanged = isWinStateChanged,
                                        now = evalNow
                                    )
                                    SocialPlatform.FACEBOOK -> DetectionEvalPayload.FacebookFrame(
                                        topPkg = topPkg,
                                        snapshot = null,
                                        scrollEvents = scrollBatch,
                                        isWindowStateChanged = isWinStateChanged,
                                        now = evalNow
                                    )
                                }
                            } else {
                                val (screenW, screenH) = getScreenDimensions()
                                val scanStartNs = System.nanoTime()
                                val builtPayload: DetectionEvalPayload = when (platform) {
                                    SocialPlatform.INSTAGRAM -> {
                                        val snap = inspectInstagramReelsLayout(topWindow.root, screenW, screenH)
                                        val durationMs = (System.nanoTime() - scanStartNs) / 1_000_000.0
                                        perfStatsTracker.recordScan(
                                            durationMs = durationMs,
                                            nodesVisited = snap.nodesVisited,
                                            platformName = platform.logName,
                                            nowMs = evalNow,
                                            logger = ::logReelCount
                                        )
                                        maybeTriggerTreeDump(topWindow.root, snap)
                                        DetectionEvalPayload.InstagramFrame(
                                            topPkg = topPkg,
                                            snapshot = snap,
                                            scrollEvents = scrollBatch,
                                            isWindowStateChanged = isWinStateChanged,
                                            now = evalNow
                                        )
                                    }
                                    SocialPlatform.YOUTUBE -> {
                                        val snap = inspectYouTubeShortsLayout(topWindow.root, screenW, screenH)
                                        val durationMs = (System.nanoTime() - scanStartNs) / 1_000_000.0
                                        perfStatsTracker.recordScan(
                                            durationMs = durationMs,
                                            nodesVisited = snap.nodesVisited,
                                            platformName = platform.logName,
                                            nowMs = evalNow,
                                            logger = ::logReelCount
                                        )
                                        maybeTriggerYouTubeTreeDump(topWindow.root, snap)
                                        DetectionEvalPayload.YouTubeFrame(
                                            topPkg = topPkg,
                                            snapshot = snap,
                                            scrollEvents = scrollBatch,
                                            isWindowStateChanged = isWinStateChanged,
                                            now = evalNow
                                        )
                                    }
                                    SocialPlatform.FACEBOOK -> {
                                        val snap = FacebookReelsDetector.evaluate(
                                            root = topWindow.root,
                                            screenW = screenW,
                                            screenH = screenH,
                                            packageName = topPkg
                                        )
                                        val durationMs = (System.nanoTime() - scanStartNs) / 1_000_000.0
                                        perfStatsTracker.recordScan(
                                            durationMs = durationMs,
                                            nodesVisited = snap.nodesVisited,
                                            platformName = platform.logName,
                                            nowMs = evalNow,
                                            logger = ::logReelCount
                                        )
                                        lastFbQuickSig = FacebookReelsDetector.computeQuickLayoutSignature(topWindow.root)
                                        lastFbQuickSigPkg = topPkg
                                        lastFbFullScanMs = evalNow
                                        maybeTriggerFacebookTreeDump(topWindow.root, snap)
                                        DetectionEvalPayload.FacebookFrame(
                                            topPkg = topPkg,
                                            snapshot = snap,
                                            scrollEvents = scrollBatch,
                                            isWindowStateChanged = isWinStateChanged,
                                            now = evalNow
                                        )
                                    }
                                }
                                lastScanTimeMs = evalNow
                                lastScannedPkg = topPkg
                                lastScannedWinId = winId
                                lastScannedChildCount = childCount
                                builtPayload
                            }
                        }
                    }
                } finally {
                    safeRecycle(topWindow.root)
                }

                if (payload != null) {
                    withContext(Dispatchers.Main) {
                        applyDetectionPayloadOnMain(payload)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val failNow = System.currentTimeMillis()
                failureTimestamps.addLast(failNow)
                while (failureTimestamps.isNotEmpty() &&
                    failNow - failureTimestamps.first() > OverlayPlayerConfig.FAILURE_WINDOW_MS
                ) {
                    failureTimestamps.removeFirst()
                }
                Log.e(
                    TAG_SERVICE,
                    "Error in background detection loop (${failureTimestamps.size}/${OverlayPlayerConfig.FAILURE_LIMIT})",
                    e
                )
                if (failureTimestamps.size >= OverlayPlayerConfig.FAILURE_LIMIT) {
                    logReelCount(
                        "DetectionLoop stopped: exceeded ${OverlayPlayerConfig.FAILURE_LIMIT} failures within ${OverlayPlayerConfig.FAILURE_WINDOW_MS}ms"
                    )
                    break
                }
                delay(OverlayPlayerConfig.BACKOFF_MS)
            }
        }
    }

    private fun drainPendingScrollEvents(): List<ScrollEventData> {
        val first = pendingScrollEvents.poll() ?: return emptyList()
        val list = ArrayList<ScrollEventData>(4)
        list.add(first)
        while (true) {
            val next = pendingScrollEvents.poll() ?: break
            list.add(next)
        }
        return list
    }

    private fun applyDetectionPayloadOnMain(payload: DetectionEvalPayload) {
        if (isServiceDestroyed) return
        when (payload) {
            is DetectionEvalPayload.NullWindow -> {
                val now = payload.now
                if (hasAnyVisibleOverlay()) {
                    if (overlayGuardNullTicks == 0) {
                        overlayGuardFirstNullMs = now
                    }
                    overlayGuardNullTicks++
                    if (overlayGuardNullTicks >= OverlayPlayerConfig.OVERLAY_NO_WINDOW_HIDE_TICKS) {
                        val elapsed = (now - overlayGuardFirstNullMs).coerceAtLeast(0L)
                        overlayGuardNullTicks = 0
                        overlayGuardFirstNullMs = 0L
                        onLeftSupportedApps("", reason = "no window", elapsedMs = elapsed)
                        return
                    }
                }
                if (ytPendingCount && ytShortsState == ReelsState.ACTIVE) {
                    val waitMs = currentYtPendingWaitMs(now)
                    if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                        logReelCount(
                            "yt skipped: identity timeout (null root) | handle=none | caption=dropped | topFrac=n/a (stableMs=0, waitMs=$waitMs)"
                        )
                        stopYtPendingCycle()
                    }
                }
                if (fbInForeground && fbReelsState == ReelsState.ACTIVE && !fbIsFrozen) {
                    if (fbPendingCount) {
                        val waitMs = now - fbPendingStartedAtMs
                        if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                            logReelCount("fb skipped: identity timeout (null root) (stableMs=0, waitMs=$waitMs)")
                            stopFbPendingCycle()
                        }
                    }
                    if (!payload.isWindowStateChanged) {
                        scheduleFbInactiveIfMissing(now, "null topApplicationWindow")
                    }
                }
            }

            is DetectionEvalPayload.ExternalPackage -> {
                overlayGuardNullTicks = 0
                overlayGuardFirstNullMs = 0L
                val exitReason = if (payload.isWindowStateChanged) "window changed" else "other app"
                onLeftSupportedApps(payload.topPkg, reason = exitReason, elapsedMs = 0L)
                if (!isHomeOrRecentsPackage(payload.topPkg)) {
                    scheduleServiceStop()
                }
            }

            is DetectionEvalPayload.InstagramFrame -> {
                overlayGuardNullTicks = 0
                overlayGuardFirstNullMs = 0L
                applyInstagramFrameOnMain(payload)
            }

            is DetectionEvalPayload.YouTubeFrame -> {
                overlayGuardNullTicks = 0
                overlayGuardFirstNullMs = 0L
                applyYouTubeFrameOnMain(payload)
            }

            is DetectionEvalPayload.FacebookFrame -> {
                overlayGuardNullTicks = 0
                overlayGuardFirstNullMs = 0L
                applyFacebookFrameOnMain(payload)
            }
        }
    }

    private fun applyInstagramFrameOnMain(frame: DetectionEvalPayload.InstagramFrame) {
        if (!isSameSupportedPlatform(_currentApp.value, frame.topPkg)) {
            updateCurrentApp(frame.topPkg)
            startMonitoringService()
            if (isTargetSocialAppPackage(frame.topPkg)) {
                markTargetAppOpenedTodayIfNeeded()
            }
        }
        foregroundHintPkg = frame.topPkg
        if (_overlayYtShortsActive.value || ytShortsState == ReelsState.ACTIVE || ytPresentSinceMs != null || ytPendingCount) {
            hideOverlayForPlatform(SocialPlatform.YOUTUBE, reason = "other app", packageName = frame.topPkg)
            resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_${frame.topPkg}")
        }
        if (_overlayFbReelsActive.value || fbInForeground || fbReelsState == ReelsState.ACTIVE || fbPresentSinceMs != null || fbPendingCount) {
            hideOverlayForPlatform(SocialPlatform.FACEBOOK, reason = "other app", packageName = frame.topPkg)
            resetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_${frame.topPkg}")
        }

        val snapshot = frame.snapshot ?: return
        val now = frame.now
        val isScrollEvent = frame.scrollEvents.isNotEmpty()
        for (scroll in frame.scrollEvents) {
            handleInstagramScrollEvent(scroll, snapshot)
        }

        val metrics = snapshot.overlayDebugMetrics()
        val hasLargePlayerContainer = snapshot.hasFullScreenClipsPager &&
            !snapshot.hasExcludedScreenId &&
            snapshot.selectedNonReelsTab.isEmpty() &&
            !snapshot.hasCommentThreadEditText &&
            !snapshot.hasVisibleEditText

        if (frame.isWindowStateChanged && !snapshot.isOverlayReelsVisible) {
            hideOverlayForPlatform(
                platform = SocialPlatform.INSTAGRAM,
                reason = "window changed (${snapshot.debugReason})",
                packageName = frame.topPkg,
                debugMetrics = metrics
            )
        } else {
            val blockedByFocus = updateInstaOverlayOnSnapshot(
                isMatched = snapshot.isOverlayReelsVisible,
                isScrollEvent = isScrollEvent,
                hasLargePlayerContainer = hasLargePlayerContainer,
                packageName = frame.topPkg,
                debugMetrics = metrics,
                missReason = snapshot.debugReason,
                now = now
            )
            if (blockedByFocus) return
        }

        if (isScrollEvent && reelsState == ReelsState.ACTIVE && !snapshot.isReelsLayout) {
            return
        }
        processReelsStateMachine(snapshot, now)
    }

    private fun applyYouTubeFrameOnMain(frame: DetectionEvalPayload.YouTubeFrame) {
        if (!isSameSupportedPlatform(_currentApp.value, frame.topPkg)) {
            updateCurrentApp(frame.topPkg)
            startMonitoringService()
            if (isTargetSocialAppPackage(frame.topPkg)) {
                markTargetAppOpenedTodayIfNeeded()
            }
        }
        foregroundHintPkg = frame.topPkg
        if (_overlayInstaReelsActive.value || reelsState == ReelsState.ACTIVE || reelsPresentSinceMs != null) {
            hideOverlayForPlatform(SocialPlatform.INSTAGRAM, reason = "other app", packageName = frame.topPkg)
            resetReelsRuntimeState(preserveLastCountedIdentity = true)
        }
        if (_overlayFbReelsActive.value || fbInForeground || fbReelsState == ReelsState.ACTIVE || fbPresentSinceMs != null || fbPendingCount) {
            hideOverlayForPlatform(SocialPlatform.FACEBOOK, reason = "other app", packageName = frame.topPkg)
            resetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_${frame.topPkg}")
        }

        val snapshot = frame.snapshot ?: return
        val now = frame.now
        val isScrollEvent = frame.scrollEvents.isNotEmpty()
        for (scroll in frame.scrollEvents) {
            handleYouTubeScrollHintData(scroll, snapshot, now)
        }

        val metrics = snapshot.overlayDebugMetrics()
        val hasLargePlayerContainer = snapshot.hasFullScreenPlayer &&
            !snapshot.hasYoutubeLogo &&
            snapshot.selectedNonShortsTab.isEmpty() &&
            !snapshot.hasBlockingSheet &&
            !snapshot.hasVisibleEditText

        if (frame.isWindowStateChanged && !snapshot.isShortsLayout) {
            hideOverlayForPlatform(
                platform = SocialPlatform.YOUTUBE,
                reason = "window changed (${snapshot.debugReason})",
                packageName = frame.topPkg,
                debugMetrics = metrics
            )
        } else {
            val blockedByFocus = updateYtOverlayOnSnapshot(
                isMatched = snapshot.isShortsLayout,
                isScrollEvent = isScrollEvent,
                hasLargePlayerContainer = hasLargePlayerContainer,
                packageName = frame.topPkg,
                debugMetrics = metrics,
                missReason = snapshot.debugReason,
                now = now
            )
            if (blockedByFocus) return
        }

        // On scroll events while ACTIVE, never treat a mid-swipe frame as layout exit
        if (!(isScrollEvent && ytShortsState == ReelsState.ACTIVE && !snapshot.isShortsLayout)) {
            processYtShortsStateMachine(snapshot, now)
        }

        if (ytPendingCount && ytShortsState == ReelsState.ACTIVE) {
            processYtPendingSnapshot(snapshot, now)
        }
    }

    private fun applyFacebookFrameOnMain(frame: DetectionEvalPayload.FacebookFrame) {
        fbInForeground = true
        fbActivePackageName = frame.topPkg
        if (!isSameSupportedPlatform(_currentApp.value, frame.topPkg)) {
            updateCurrentApp(frame.topPkg)
            startMonitoringService()
            if (isTargetSocialAppPackage(frame.topPkg)) {
                markTargetAppOpenedTodayIfNeeded()
            }
        }
        foregroundHintPkg = frame.topPkg
        if (_overlayInstaReelsActive.value || reelsState == ReelsState.ACTIVE || reelsPresentSinceMs != null) {
            hideOverlayForPlatform(SocialPlatform.INSTAGRAM, reason = "other app", packageName = frame.topPkg)
            resetReelsRuntimeState(preserveLastCountedIdentity = true)
        }
        if (_overlayYtShortsActive.value || ytShortsState == ReelsState.ACTIVE || ytPresentSinceMs != null || ytPendingCount) {
            hideOverlayForPlatform(SocialPlatform.YOUTUBE, reason = "other app", packageName = frame.topPkg)
            resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_${frame.topPkg}")
        }

        val snapshot = frame.snapshot ?: return
        processFacebookSnapshotOnMain(
            snapshot = snapshot,
            scrollEvents = frame.scrollEvents,
            isWindowStateChanged = frame.isWindowStateChanged,
            effectivePkg = frame.topPkg,
            now = frame.now
        )
    }

    private fun inspectYouTubeShortsLayout(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): YtShortsLayoutSnapshot {
        val snapshot = YouTubeShortsDetector.evaluate(
            root = root,
            screenW = screenW,
            screenH = screenH
        )
        if (!snapshot.isShortsLayout) {
            val now = System.currentTimeMillis()
            if (now - lastYtNonShortsReasonLogTimeMs >= YouTubeShortsConfig.NON_SHORTS_LOG_THROTTLE_MS) {
                lastYtNonShortsReasonLogTimeMs = now
                logReelCount("yt layout not Shorts: ${snapshot.debugReason}")
            }
        }
        return snapshot
    }

    /**
     * Scroll event is a swipe transition hint only (never resets state to INACTIVE).
     * Cancels any previous pending timer and starts a fresh 100ms unified-loop polling cycle.
     */
    private fun handleYouTubeScrollHintData(
        scroll: ScrollEventData,
        snapshot: YtShortsLayoutSnapshot?,
        now: Long
    ) {
        val sourceViewId = scroll.sourceViewId

        if (ytShortsState != ReelsState.ACTIVE) return
        if (snapshot?.hasVisibleEditText == true) return

        // Swipe transition = new reel signal, NOT exit -> cancel any pending INACTIVE countdown
        lastYtScrollHintTimeMs = now
        ytMissingSinceMs = null
        updateLastScrollTime()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && scroll.scrollDeltaY < 0) {
            logReelCount(
                "backward swipe detected (platform=youtube, scrollDeltaY=${scroll.scrollDeltaY}, useForSkip=${YouTubeShortsConfig.USE_SCROLL_DIRECTION_FOR_SKIP})"
            )
        }

        // Restart pending identity cycle for the new swipe
        startYtPendingCycle("scroll_hint(${sourceViewId.ifEmpty { "unknown" }})", now)

        logReelCount(
            "yt scroll hint: sourceId=${sourceViewId.ifEmpty { "null" }} | ytShortsState=$ytShortsState | pendingCount=true (poll restarted)"
        )

        // Preserve existing Daily Limit Enforcement behavior
        if (cachedDailyProtectionEnabled && cachedTodayTotal >= cachedDailyGoal) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            showLimitReachedToast(YouTubeShortsConfig.PACKAGE_NAME)
        }
    }

    private fun processYtShortsStateMachine(snapshot: YtShortsLayoutSnapshot, now: Long) {
        if (snapshot.isShortsLayout) {
            // Layout matched -> cancel any pending INACTIVE transition
            ytMissingSinceMs = null

            when (ytShortsState) {
                ReelsState.INACTIVE -> {
                    val presentSince = ytPresentSinceMs
                    if (presentSince == null) {
                        ytPresentSinceMs = now
                    } else if (now - presentSince >= YouTubeShortsConfig.ACTIVE_DEBOUNCE_MS) {
                        transitionYtToActive(snapshot, now)
                    }
                }
                ReelsState.ACTIVE -> {
                    onYtActiveSnapshotObserved(snapshot, now)
                }
            }
        } else {
            // Transition frame with missing right column / empty identity must NOT
            // immediately change state or cancel the pending polling timer.
            // Only start the 1000ms INACTIVE timer when BOTH reel_recycler AND right column are missing.
            val bothMissing = !snapshot.hasReelRecycler && !snapshot.rightColumn.matched
            if (bothMissing || snapshot.hasVisibleEditText) {
                handleYtLayoutMissing(now, snapshot.debugReason)
            }
        }
    }

    private fun handleYtLayoutMissing(now: Long, reason: String) {
        ytPresentSinceMs = null

        if (ytShortsState == ReelsState.ACTIVE) {
            // Keep state ACTIVE and keep pending poll running during transition frames.
            // Only transition INACTIVE after 1000ms of continuous absence.
            val missingSince = ytMissingSinceMs
            if (missingSince == null) {
                ytMissingSinceMs = now
            } else if (now - missingSince >= YouTubeShortsConfig.INACTIVE_DEBOUNCE_MS) {
                transitionYtToInactive(reason)
            }
        }
    }

    private fun transitionYtToActive(snapshot: YtShortsLayoutSnapshot, now: Long) {
        expireYtIdentityHistoryIfNeeded(now)
        ytShortsState = ReelsState.ACTIVE
        ytPresentSinceMs = null
        ytMissingSinceMs = null
        updateYtShortsActive(true)
        updateLastScrollTime()

        if (snapshot.isAd) {
            val adKey = "${snapshot.adMatchedLabel}|${snapshot.identity.normalizedKey()}"
            lastLoggedSkippedYtAdKey = adKey
            logReelCount(
                "yt state INACTIVE -> ACTIVE (ad skipped: label='${snapshot.adMatchedLabel}' | handle=${snapshot.identity.channel.ifEmpty { "none" }} | ${snapshot.debugReason})"
            )
            return
        }
        lastLoggedSkippedYtAdKey = null

        val seedIdentity = if (!snapshot.identity.isEmpty && !isDuplicateInRecentYtIdentities(snapshot.identity)) {
            snapshot.identity
        } else {
            null
        }
        startYtPendingCycle("INACTIVE->ACTIVE", now, seedIdentity = seedIdentity)

        logReelCount(
            "yt state INACTIVE -> ACTIVE (pendingCount=true | ${snapshot.debugReason} | handle=${snapshot.identity.channel.ifEmpty { "none" }} | caption=${snapshot.identity.captionStatusLabel()} | topFrac=${snapshot.identity.formatTopFrac()})"
        )
    }

    private fun transitionYtToInactive(reason: String) {
        if (ytShortsState == ReelsState.INACTIVE) return
        ytShortsState = ReelsState.INACTIVE
        ytPresentSinceMs = null
        ytMissingSinceMs = null
        lastLoggedSkippedYtAdKey = null
        stopYtPendingCycle()
        updateYtShortsActive(false)
        if (_overlayYtShortsActive.value) {
            hideOverlayForPlatform(
                platform = SocialPlatform.YOUTUBE,
                reason = "reels UI gone",
                packageName = _currentApp.value.ifEmpty { YouTubeShortsConfig.PACKAGE_NAME }
            )
        }
        logReelCount(
            "yt state ACTIVE -> INACTIVE ($reason | recentIdentitiesPreserved=${ytRecentCountedIdentities.size})"
        )
    }

    /**
     * Called on accessibility snapshots while Shorts is ACTIVE.
     * - Skips ads without starting a count cycle.
     * - If a late caption arrives for the currently counted handle, updates key silently.
     * - If a brand-new handle appears while not pending (e.g. swipe without scroll event),
     *   starts the 100ms pending cycle so it resolves deterministically in the detection loop.
     */
    private fun onYtActiveSnapshotObserved(snapshot: YtShortsLayoutSnapshot, now: Long) {
        expireYtIdentityHistoryIfNeeded(now)

        if (snapshot.isAd) {
            if (ytPendingCount) {
                stopYtPendingCycle()
            }
            val adKey = "${snapshot.adMatchedLabel}|${snapshot.identity.normalizedKey()}"
            if (lastLoggedSkippedYtAdKey != adKey) {
                lastLoggedSkippedYtAdKey = adKey
                logReelCount(
                    "yt skipped: ad (label='${snapshot.adMatchedLabel}') | handle=${snapshot.identity.channel.ifEmpty { "none" }}"
                )
            }
            return
        }
        lastLoggedSkippedYtAdKey = null

        val currentIdentity = snapshot.identity
        if (currentIdentity.isEmpty) return

        // If caption arrived later for the same handle, update stored key without counting
        if (tryRefineLateCaptionForSameHandle(currentIdentity, now, waitMs = currentYtPendingWaitMs(now))) {
            return
        }

        // If polling is already active, processYtPendingSnapshot handles it on this tick
        if (ytPendingCount) return

        // If a new identity appeared without a prior scroll event, start 100ms polling now
        if (!isDuplicateInRecentYtIdentities(currentIdentity)) {
            startYtPendingCycle("identity_change", now, seedIdentity = currentIdentity)
        }
    }

    private fun startYtPendingCycle(
        reason: String,
        now: Long,
        seedIdentity: YtShortIdentity? = null
    ) {
        ytPendingCount = true
        ytPendingStartedAtMs = now
        ytPendingReason = reason
        if (seedIdentity != null && !seedIdentity.isEmpty) {
            ytStableIdentity = seedIdentity
            ytStableSinceMs = now
        } else {
            ytStableIdentity = null
            ytStableSinceMs = 0L
        }
    }

    private fun stopYtPendingCycle() {
        ytPendingCount = false
        ytPendingStartedAtMs = 0L
        ytPendingReason = ""
        ytStableIdentity = null
        ytStableSinceMs = 0L
    }

    private fun currentYtPendingWaitMs(now: Long): Long {
        return if (ytPendingCount && ytPendingStartedAtMs > 0L) {
            (now - ytPendingStartedAtMs).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    /**
     * Evaluates a YouTube Shorts snapshot while pendingCount == true (driven at 100ms by detection loop).
     * - Keeps polling on transition frames (empty identity / transient right-column failure) without changing state.
     * - Requires non-empty identity to remain continuously same for 300ms (stableMs >= 300) before counting.
     * - Times out cleanly at 2000ms with "yt skipped: identity timeout" if identity stays empty.
     */
    private fun processYtPendingSnapshot(snapshot: YtShortsLayoutSnapshot, now: Long) {
        if (!ytPendingCount || ytShortsState != ReelsState.ACTIVE) {
            stopYtPendingCycle()
            return
        }

        val waitMs = currentYtPendingWaitMs(now)
        expireYtIdentityHistoryIfNeeded(now)

        // If layout matched on this poll, clear any transient missing timer
        if (snapshot.isShortsLayout) {
            ytMissingSinceMs = null
        }

        if (snapshot.isAd) {
            val adKey = "${snapshot.adMatchedLabel}|${snapshot.identity.normalizedKey()}"
            if (lastLoggedSkippedYtAdKey != adKey) {
                lastLoggedSkippedYtAdKey = adKey
                logReelCount(
                    "yt skipped: ad (label='${snapshot.adMatchedLabel}') | handle=${snapshot.identity.channel.ifEmpty { "none" }} | waitMs=$waitMs"
                )
            }
            stopYtPendingCycle()
            return
        }
        lastLoggedSkippedYtAdKey = null

        val identity = snapshot.identity

        // Case 1: Settled identity is still empty (e.g. mid-swipe transition frame) -> keep polling up to 2000ms
        if (identity.isEmpty) {
            ytStableIdentity = null
            ytStableSinceMs = 0L
            if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount(
                    "yt skipped: identity timeout | handle=none | caption=dropped | topFrac=n/a (stableMs=0, waitMs=$waitMs)"
                )
                stopYtPendingCycle()
            }
            return
        }

        // Case 2: Late caption arrived for the same handle -> refine stored key, do NOT count as new reel
        if (tryRefineLateCaptionForSameHandle(identity, now, waitMs = waitMs)) {
            return
        }

        // Case 3: Identity is already in last 5 counted identities (backward scroll / duplicate)
        if (isDuplicateInRecentYtIdentities(identity)) {
            ytStableIdentity = null
            ytStableSinceMs = 0L
            val waitingForNewSwipeReel = ytPendingReason.startsWith("scroll_hint")
            if (!(waitingForNewSwipeReel && waitMs < YouTubeShortsConfig.PENDING_MAX_WAIT_MS)) {
                logReelCount(
                    "yt skipped: already counted recently (last ${YouTubeShortsConfig.RECENT_IDENTITY_HISTORY_SIZE}) | handle=${identity.channel} | caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | topFrac=${identity.formatTopFrac()} (stableMs=0, waitMs=$waitMs)"
                )
                stopYtPendingCycle()
            }
            return
        }

        // Case 4: New non-empty settled identity -> track continuous 300ms stability
        val prevStable = ytStableIdentity
        if (prevStable != null && prevStable.channel == identity.channel) {
            // Same handle stayed settled; preserve ytStableSinceMs and upgrade caption if it arrived
            ytStableIdentity = if (identity.titlePart.isNotEmpty() || prevStable.titlePart.isEmpty()) {
                identity
            } else {
                prevStable.copy(handleTopFrac = identity.handleTopFrac ?: prevStable.handleTopFrac)
            }
        } else {
            ytStableIdentity = identity
            ytStableSinceMs = now
        }

        val stableId = ytStableIdentity ?: identity
        val stableMs = if (ytStableSinceMs > 0L) (now - ytStableSinceMs).coerceAtLeast(0L) else 0L

        if (stableMs >= YouTubeShortsConfig.IDENTITY_STABILITY_MS) {
            val elapsedSinceLastCount = now - lastYtCountTimeMs
            if (lastYtCountTimeMs > 0L &&
                elapsedSinceLastCount < YouTubeShortsConfig.COUNT_COOLDOWN_MS &&
                waitMs < YouTubeShortsConfig.PENDING_MAX_WAIT_MS
            ) {
                // Still in 700ms cooldown; retry on next 100ms tick instead of dropping the count
                return
            }
            commitYtShortCount(
                identity = stableId,
                stableMs = stableMs,
                waitMs = waitMs,
                triggerReason = ytPendingReason.ifEmpty { "identity_change" }
            )
        } else if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
            if (stableMs >= YouTubeShortsConfig.POLL_INTERVAL_MS) {
                commitYtShortCount(
                    identity = stableId,
                    stableMs = stableMs,
                    waitMs = waitMs,
                    triggerReason = "pending_timeout_fallback"
                )
            } else {
                logReelCount(
                    "yt skipped: identity timeout (unstable) | handle=${stableId.channel} | caption=${stableId.captionStatusLabel()} | topFrac=${stableId.formatTopFrac()} (stableMs=$stableMs, waitMs=$waitMs)"
                )
                stopYtPendingCycle()
            }
        }
    }

    /**
     * If caption arrives late (or updates) while handle is unchanged from the last counted reel,
     * update the stored key WITHOUT counting as a new reel.
     */
    private fun tryRefineLateCaptionForSameHandle(
        identity: YtShortIdentity,
        now: Long,
        waitMs: Long
    ): Boolean {
        val latest = lastCountedYtShortIdentity ?: return false
        if (identity.channel != latest.channel) return false
        if (identity.normalizedKey() == latest.normalizedKey()) return false

        val wasHandleOnly = latest.titlePart.isEmpty() && identity.titlePart.isNotEmpty()
        val withinLateWindow = (now - lastYtCountTimeMs) <= YouTubeShortsConfig.LATE_CAPTION_WINDOW_MS
        if (!wasHandleOnly && !withinLateWindow) return false

        val oldKey = latest.normalizedKey()
        updateLatestYtCountedIdentityKey(identity)
        if (ytPendingCount) {
            stopYtPendingCycle()
        }
        logReelCount(
            "yt skipped: late caption for same handle (key updated: $oldKey -> ${identity.normalizedKey()}) | handle=${identity.channel} | caption=${identity.captionStatusLabel()} | topFrac=${identity.formatTopFrac()} (stableMs=0, waitMs=$waitMs)"
        )
        return true
    }

    private fun commitYtShortCount(
        identity: YtShortIdentity,
        stableMs: Long,
        waitMs: Long,
        triggerReason: String
    ) {
        val now = System.currentTimeMillis()
        expireYtIdentityHistoryIfNeeded(now)
        recordYtCountedIdentity(identity)
        lastYtCountTimeMs = now
        stopYtPendingCycle()
        updateLastScrollTime()

        logReelCount(
            "yt counted: handle=${identity.channel} | caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | topFrac=${identity.formatTopFrac()} (stableMs=$stableMs, waitMs=$waitMs) | reason=$triggerReason"
        )
        incrementCountForPackage(YouTubeShortsConfig.PACKAGE_NAME)

        // Preserve existing Daily Limit Enforcement
        if (cachedDailyProtectionEnabled && cachedTodayTotal + 1 >= cachedDailyGoal) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            showLimitReachedToast(YouTubeShortsConfig.PACKAGE_NAME)
        }
    }

    private fun expireYtIdentityHistoryIfNeeded(now: Long) {
        if (lastYtCountTimeMs > 0L &&
            now - lastYtCountTimeMs >= YouTubeShortsConfig.IDENTITY_HISTORY_EXPIRE_MS &&
            (ytRecentCountedIdentities.isNotEmpty() || lastCountedYtShortIdentity != null)
        ) {
            ytRecentCountedIdentities.clear()
            lastCountedYtShortIdentity = null
        }
    }

    private fun isDuplicateInRecentYtIdentities(candidate: YtShortIdentity): Boolean {
        val candidateKey = candidate.normalizedKey()
        return ytRecentCountedIdentities.any { existing ->
            existing.normalizedKey() == candidateKey ||
                (existing.channel == candidate.channel && (candidate.titlePart.isEmpty() || existing.titlePart.isEmpty()))
        }
    }

    private fun recordYtCountedIdentity(identity: YtShortIdentity) {
        lastCountedYtShortIdentity = identity
        val key = identity.normalizedKey()
        val iter = ytRecentCountedIdentities.iterator()
        while (iter.hasNext()) {
            if (iter.next().normalizedKey() == key) {
                iter.remove()
            }
        }
        ytRecentCountedIdentities.addLast(identity)
        while (ytRecentCountedIdentities.size > YouTubeShortsConfig.RECENT_IDENTITY_HISTORY_SIZE) {
            ytRecentCountedIdentities.removeFirst()
        }
    }

    private fun updateLatestYtCountedIdentityKey(refined: YtShortIdentity) {
        lastCountedYtShortIdentity = refined
        if (ytRecentCountedIdentities.isNotEmpty()) {
            ytRecentCountedIdentities.removeLast()
            ytRecentCountedIdentities.addLast(refined)
        } else {
            ytRecentCountedIdentities.addLast(refined)
        }
    }

    private fun resetYtShortsRuntimeState(
        preserveLastCountedIdentity: Boolean,
        reason: String = "reset"
    ) {
        stopYtPendingCycle()
        ytPresentSinceMs = null
        ytMissingSinceMs = null
        lastYtScrollHintTimeMs = 0L
        lastLoggedSkippedYtAdKey = null
        if (ytShortsState != ReelsState.INACTIVE) {
            ytShortsState = ReelsState.INACTIVE
            updateYtShortsActive(false)
            logReelCount("yt state ACTIVE -> INACTIVE ($reason)")
        }
        if (!preserveLastCountedIdentity) {
            lastCountedYtShortIdentity = null
            ytRecentCountedIdentities.clear()
        }
    }

    // =========================================================================
    // LEGACY YOUTUBE SHORTS DETECTION (KEPT FOR REFERENCE)
    // =========================================================================

    @Suppress("unused")
    private fun checkYouTubeShortsDebounced(root: AccessibilityNodeInfo?): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastYtShortsCheckTime > 250L) {
            cachedIsYtShorts = isYouTubeShortsActive(root)
            lastYtShortsCheckTime = now
        }
        return cachedIsYtShorts
    }

    private fun isYouTubeShortsActive(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val indicators = ShortsIndicators()
        try {
            checkShortsRecursive(root, indicators)
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error during YouTube Shorts check", e)
        }
        return indicators.isShorts()
    }

    private class ShortsIndicators {
        var hasShortsResourceId = false
        var hasShortsKeywords = false
        var isStandardVideo = false
        var hasHomepageHeader = false
        var shortsSpecificButtons = 0

        fun isShorts(): Boolean {
            if (shortsSpecificButtons >= 2 && (hasShortsResourceId || hasShortsKeywords)) {
                return true
            }
            if (isStandardVideo) return false
            if (shortsSpecificButtons >= 2) return true
            if (hasHomepageHeader && shortsSpecificButtons == 0) return false
            if (hasShortsResourceId && shortsSpecificButtons >= 1) return true
            if (hasShortsResourceId || hasShortsKeywords) {
                return !hasHomepageHeader
            }
            return false
        }
    }

    private fun checkShortsRecursive(node: AccessibilityNodeInfo?, indicators: ShortsIndicators) {
        if (node == null) return

        try {
            val isVisible = try { node.isVisibleToUser } catch (_: Exception) { false }
            val id = try { node.viewIdResourceName ?: "" } catch (_: Exception) { "" }
            if (id.isNotEmpty()) {
                val lowerId = id.lowercase()
                if (isVisible) {
                    if (lowerId.contains("time_bar") ||
                        lowerId.contains("scrubber") ||
                        lowerId.contains("time_remaining") ||
                        lowerId.contains("time_passed") ||
                        lowerId.contains("current_time") ||
                        lowerId.contains("time_bar_wrapper")
                    ) {
                        indicators.isStandardVideo = true
                    }
                    if (lowerId.contains("search_button") ||
                        lowerId.contains("notification_button") ||
                        lowerId.contains("youtube_logo")
                    ) {
                        indicators.hasHomepageHeader = true
                    }
                    if (lowerId.contains("like_button") ||
                        lowerId.contains("dislike_button") ||
                        lowerId.contains("comments_button") ||
                        lowerId.contains("comment_button") ||
                        lowerId.contains("share_button") ||
                        lowerId.contains("remix_button") ||
                        lowerId.contains("pivot_button") ||
                        lowerId.contains("subscribe_button")
                    ) {
                        indicators.shortsSpecificButtons++
                    }
                }
                if (lowerId.contains("shorts") || lowerId.contains("reel")) {
                    if (!lowerId.contains("tab") && !lowerId.contains("button") && !lowerId.contains("navigation")) {
                        indicators.hasShortsResourceId = true
                    }
                }
            }

            val cls = try { node.className?.toString() ?: "" } catch (_: Exception) { "" }
            if (cls.isNotEmpty()) {
                val lowerCls = cls.lowercase()
                if (lowerCls.contains("shorts") || lowerCls.contains("reel")) {
                    indicators.hasShortsKeywords = true
                }
            }

            val text = try { node.text?.toString() ?: "" } catch (_: Exception) { "" }
            if (text.isNotEmpty() && isVisible) {
                if (text.contains(" / ") && text.matches(Regex(""".*\d+:\d+\s*/\s*\d+:\d+.*"""))) {
                    indicators.isStandardVideo = true
                }
                val lowerText = text.lowercase()
                if (lowerText == "home" || lowerText == "subscriptions" || lowerText == "you" || lowerText == "library") {
                    indicators.hasHomepageHeader = true
                }
            }

            val contentDesc = try { node.contentDescription?.toString() ?: "" } catch (_: Exception) { "" }
            if (contentDesc.isNotEmpty()) {
                val lowerDesc = contentDesc.lowercase()
                if (isVisible) {
                    if (lowerDesc.equals("youtube", ignoreCase = true) ||
                        lowerDesc.contains("search") ||
                        lowerDesc.contains("notifications")
                    ) {
                        indicators.hasHomepageHeader = true
                    }
                }
                if (lowerDesc.contains("dislike") ||
                    lowerDesc.contains("remix") ||
                    lowerDesc.contains("share this video") ||
                    lowerDesc.contains("comments") ||
                    lowerDesc.contains("dislike this video") ||
                    lowerDesc.contains("share video") ||
                    lowerDesc.contains("dislikes")
                ) {
                    indicators.shortsSpecificButtons++
                }
            }

            val childCount = try { node.childCount } catch (_: Exception) { 0 }
            for (i in 0 until childCount) {
                val child = try { node.getChild(i) } catch (_: Exception) { null }
                if (child != null) {
                    checkShortsRecursive(child, indicators)
                    safeRecycle(child)
                }
            }
        } catch (_: Exception) {
            // Ignore individual node exceptions to continue traversal safely
        }
    }

    private fun isTimestamp(text: String): Boolean {
        val clean = text.trim()
        return clean.matches(Regex("""\d{1,2}:\d{2}(:\d{2})?""")) ||
                clean.contains("%") ||
                clean.contains(" / ")
    }

    // =========================================================================
    // FACEBOOK REELS — GEOMETRY STATE MACHINE, FREEZE & UNIFIED 100ms POLL
    // (com.facebook.katana & com.facebook.lite; scanned on detectDispatcher)
    // =========================================================================

    private fun processFacebookSnapshotOnMain(
        snapshot: FbReelsLayoutSnapshot,
        scrollEvents: List<ScrollEventData>,
        isWindowStateChanged: Boolean,
        effectivePkg: String,
        now: Long
    ) {
        val isScrollEvent = scrollEvents.isNotEmpty()
        for (scroll in scrollEvents) {
            handleFacebookScrollHintData(scroll, effectivePkg, now)
        }

        // Separate overlay visibility tracker (300ms stable show; immediate hide on miss)
        val isFbOverlayMatched = !snapshot.isSheetFrozen &&
            snapshot.isReelsLayout &&
            snapshot.excludedScreenReason.isEmpty() &&
            snapshot.selectedNonReelsTab.isEmpty()
        val hasLargePlayerContainer = !snapshot.isSheetFrozen &&
            snapshot.excludedScreenReason.isEmpty() &&
            snapshot.selectedNonReelsTab.isEmpty() &&
            snapshot.hasFullScreenContainer
        val metrics = snapshot.overlayDebugMetrics()

        if (isWindowStateChanged && !isFbOverlayMatched) {
            hideOverlayForPlatform(
                platform = SocialPlatform.FACEBOOK,
                reason = "window changed (${snapshot.debugReason})",
                packageName = effectivePkg,
                debugMetrics = metrics
            )
        } else {
            val blockedByFocus = updateFbOverlayOnSnapshot(
                isMatched = isFbOverlayMatched,
                isScrollEvent = isScrollEvent,
                hasLargePlayerContainer = hasLargePlayerContainer,
                packageName = effectivePkg,
                debugMetrics = metrics,
                missReason = snapshot.debugReason,
                now = now
            )
            if (blockedByFocus) return
        }

        // FREEZE state when comments panel, share sheet, or bottom sheet is open
        if (snapshot.isSheetFrozen) {
            if (fbReelsState == ReelsState.ACTIVE) {
                enterFbFrozenState(snapshot.freezeReason)
            } else {
                fbPresentSinceMs = null
            }
            return
        } else if (fbIsFrozen) {
            fbIsFrozen = false
            logReelCount("fb state UNFROZEN -> ACTIVE (sheet closed)")
        }

        if (snapshot.isReelsLayout) {
            fbMissingSinceMs = null

            if (fbReelsState == ReelsState.INACTIVE) {
                val presentSince = fbPresentSinceMs
                if (presentSince == null) {
                    fbPresentSinceMs = now
                } else if (now - presentSince >= FacebookReelsConfig.ACTIVE_DEBOUNCE_MS) {
                    transitionFbToActive(snapshot, now)
                }
            } else {
                // Already ACTIVE
                expireFbIdentityHistoryIfNeeded(now)
                if (snapshot.isAd) {
                    if (fbPendingCount) {
                        val waitMs = now - fbPendingStartedAtMs
                        logReelCount(
                            "fb skipped: ad reel (exact match='${snapshot.adMatchedLabel}') | author=${snapshot.identity.author.ifEmpty { "none" }} | waitMs=$waitMs"
                        )
                        stopFbPendingCycle()
                    }
                    return
                }

                val identity = snapshot.identity
                if (snapshot.hasFullScreenContainer &&
                    snapshot.rightColumn.hasCoreActionRoles &&
                    identity.hasValidAuthor &&
                    !fbPendingCount
                ) {
                    if (tryRefineLateFbCaption(identity, now)) {
                        logReelCount("fb skipped: late caption within 1s (key updated='${identity.normalizedKey()}')")
                    } else if (!isInRecentFbIdentities(identity)) {
                        startFbPendingCycle(
                            reason = "identity_change",
                            now = now,
                            seedIdentity = identity
                        )
                    }
                }
            }
        } else {
            // Layout not matched as Facebook Reels
            fbPresentSinceMs = null

            if (now - lastFbNonReelsReasonLogTimeMs >= FacebookReelsConfig.NON_REELS_LOG_THROTTLE_MS) {
                lastFbNonReelsReasonLogTimeMs = now
                logReelCount(
                    "fb layout not Reels (${snapshot.profileName}): ${snapshot.debugReason} " +
                        "(nodes=${snapshot.nodesVisited}, rightCandidates=${snapshot.rightColumn.rawCandidateCount}, " +
                        "aligned=${snapshot.rightColumn.alignedNodesBottomToTop.size})"
                )
            }

            // Never trigger INACTIVE transition from a scroll/swipe transition frame
            if (!isScrollEvent && fbReelsState == ReelsState.ACTIVE) {
                scheduleFbInactiveIfMissing(now, snapshot.debugReason)
            }
        }

        if (fbPendingCount && fbReelsState == ReelsState.ACTIVE && !fbIsFrozen) {
            processFbPendingSnapshot(snapshot, effectivePkg, now)
        }
    }

    private fun handleFacebookScrollHintData(
        scroll: ScrollEventData,
        packageName: String,
        now: Long
    ) {
        if (fbReelsState != ReelsState.ACTIVE) return
        val sourceLabel = scroll.sourceViewId.substringAfterLast("/")
            .ifEmpty { scroll.sourceClass.substringAfterLast(".").ifEmpty { "unknown" } }
        if (fbIsFrozen) {
            logReelCount("fb scroll ignored: state FROZEN (comments/share sheet open)")
            return
        }
        fbMissingSinceMs = null
        updateLastScrollTime()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && scroll.scrollDeltaY < 0) {
            logReelCount(
                "backward swipe detected (platform=facebook, scrollDeltaY=${scroll.scrollDeltaY}, useForSkip=${FacebookReelsConfig.USE_SCROLL_DIRECTION_FOR_SKIP})"
            )
        }
        startFbPendingCycle(
            reason = "scroll_hint(src=$sourceLabel)",
            now = now,
            seedIdentity = null
        )
        logReelCount("fb scroll hint: src=$sourceLabel -> pendingCount=true (100ms poll)")
        checkFbDailyLimitIfNeeded(packageName)
    }

    private fun transitionFbToActive(snapshot: FbReelsLayoutSnapshot, now: Long) {
        if (fbReelsState == ReelsState.ACTIVE) return
        expireFbIdentityHistoryIfNeeded(now)
        fbReelsState = ReelsState.ACTIVE
        fbIsFrozen = false
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        updateFbReelsActive(true)
        updateLastScrollTime()

        if (snapshot.isAd) {
            logReelCount(
                "fb state INACTIVE -> ACTIVE (ad skipped: exact match='${snapshot.adMatchedLabel}' | " +
                    "profile=${snapshot.profileName} | ${snapshot.debugReason})"
            )
            return
        }

        val seed = if (snapshot.hasFullScreenContainer &&
            snapshot.rightColumn.hasCoreActionRoles &&
            snapshot.identity.hasValidAuthor
        ) {
            snapshot.identity
        } else {
            null
        }
        startFbPendingCycle(
            reason = "INACTIVE->ACTIVE",
            now = now,
            seedIdentity = seed
        )
        logReelCount(
            "fb state INACTIVE -> ACTIVE (pendingCount=true | profile=${snapshot.profileName} | " +
                "seedKey=${seed?.normalizedKey() ?: "EMPTY"} | authorPattern=${seed?.authorPattern ?: "none"} | " +
                "coreRoles=${snapshot.rightColumn.coreActionRoleCount}/3 | ${snapshot.debugReason})"
        )
    }

    private fun scheduleFbInactiveIfMissing(now: Long, reason: String) {
        if (fbReelsState != ReelsState.ACTIVE || fbIsFrozen) return
        val missingSince = fbMissingSinceMs
        if (missingSince == null) {
            fbMissingSinceMs = now
        } else if (now - missingSince >= FacebookReelsConfig.INACTIVE_DEBOUNCE_MS) {
            transitionFbToInactive("missing >= 1000ms ($reason)")
        }
    }

    private fun transitionFbToInactive(reason: String) {
        val wasActive = fbReelsState == ReelsState.ACTIVE
        fbReelsState = ReelsState.INACTIVE
        fbIsFrozen = false
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        stopFbPendingCycle()
        updateFbReelsActive(false)
        if (_overlayFbReelsActive.value) {
            hideOverlayForPlatform(
                platform = SocialPlatform.FACEBOOK,
                reason = "reels UI gone",
                packageName = fbActivePackageName
            )
        }
        if (wasActive) {
            logReelCount("fb state ACTIVE -> INACTIVE ($reason)")
        }
    }

    private fun enterFbFrozenState(freezeReason: String) {
        fbMissingSinceMs = null
        val wasPending = fbPendingCount
        val waitMs = if (wasPending) System.currentTimeMillis() - fbPendingStartedAtMs else 0L
        stopFbPendingCycle()
        if (!fbIsFrozen) {
            fbIsFrozen = true
            val pendingNote = if (wasPending) " | pending cancelled (waitMs=$waitMs)" else ""
            logReelCount("fb state FROZEN ($freezeReason)$pendingNote")
        }
    }

    private fun startFbPendingCycle(
        reason: String,
        now: Long,
        seedIdentity: FbReelIdentity?
    ) {
        fbPendingCount = true
        fbPendingStartedAtMs = now
        fbPendingReason = reason
        if (seedIdentity != null && !seedIdentity.isEmpty) {
            fbStableIdentity = seedIdentity
            fbStableSinceMs = now
        } else {
            fbStableIdentity = null
            fbStableSinceMs = 0L
        }
    }

    private fun stopFbPendingCycle() {
        fbPendingCount = false
        fbPendingStartedAtMs = 0L
        fbPendingReason = ""
        fbStableIdentity = null
        fbStableSinceMs = 0L
    }

    private fun processFbPendingSnapshot(
        snapshot: FbReelsLayoutSnapshot,
        effectivePkg: String,
        now: Long
    ) {
        if (!fbPendingCount || !fbInForeground || isServiceDestroyed || fbReelsState != ReelsState.ACTIVE || fbIsFrozen) {
            stopFbPendingCycle()
            return
        }

        val waitMs = now - fbPendingStartedAtMs
        expireFbIdentityHistoryIfNeeded(now)

        if (snapshot.isSheetFrozen) {
            enterFbFrozenState(snapshot.freezeReason)
            return
        }

        // Never count on Notifications, Search, or Profile screens
        if (snapshot.excludedScreenReason.isNotEmpty()) {
            logReelCount("fb skipped: excluded screen (${snapshot.excludedScreenReason}) (stableMs=0, waitMs=$waitMs)")
            stopFbPendingCycle()
            return
        }

        if (snapshot.isReelsLayout) {
            fbMissingSinceMs = null
        }

        // Skip ads on multilingual exact/delimited match
        if (snapshot.isAd) {
            logReelCount(
                "fb skipped: ad reel (exact match='${snapshot.adMatchedLabel}') | " +
                    "author=${snapshot.identity.author.ifEmpty { "none" }} | waitMs=$waitMs"
            )
            stopFbPendingCycle()
            return
        }

        // Require isReelsLayout=true, hasFullScreen=true, and >= 3 core right-column roles
        if (!snapshot.isReelsLayout ||
            !snapshot.hasFullScreenContainer ||
            !snapshot.rightColumn.hasCoreActionRoles
        ) {
            fbStableIdentity = null
            fbStableSinceMs = 0L
            if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                val failReason = when {
                    !snapshot.isReelsLayout -> "not Reels layout (${snapshot.debugReason})"
                    !snapshot.hasFullScreenContainer -> "no full-screen container"
                    else -> "missing Like/Comment/Share right-column roles (${snapshot.rightColumn.coreActionRoleCount}/3, order=${snapshot.rightColumn.detectedOrderLabel})"
                }
                logReelCount("fb skipped: $failReason (stableMs=0, waitMs=$waitMs)")
                stopFbPendingCycle()
            }
            return
        }

        // Require valid author parsed strictly from patterns a > b > c > d
        val identity = snapshot.identity
        if (!identity.hasValidAuthor) {
            fbStableIdentity = null
            fbStableSinceMs = 0L
            if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount(
                    "fb skipped: no valid author | authorPattern=none | caption=${identity.captionStatusLabel()} | " +
                        "coreRoles=${snapshot.rightColumn.coreActionRoleCount}/3 (stableMs=0, waitMs=$waitMs)"
                )
                stopFbPendingCycle()
            }
            return
        }

        // Late caption arrival within 1s with same author updates key without counting
        if (tryRefineLateFbCaption(identity, now)) {
            logReelCount(
                "fb skipped: late caption for same author within 1s (key updated='${identity.normalizedKey()}') | " +
                    "authorPattern=${identity.authorPattern} | waitMs=$waitMs"
            )
            stopFbPendingCycle()
            return
        }

        // Duplicate protection against last 5 counted identities (backward scroll)
        if (isInRecentFbIdentities(identity)) {
            if (fbPendingReason.startsWith("scroll_hint") && waitMs < FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                // Old reel still settling out after swipe hint; keep polling for new reel
                fbStableIdentity = null
                fbStableSinceMs = 0L
                return
            }
            logReelCount(
                "fb skipped: already counted recently (last ${FacebookReelsConfig.RECENT_IDENTITY_HISTORY_SIZE}) | " +
                    "author=${identity.author} | authorPattern=${identity.authorPattern} | " +
                    "caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | " +
                    "topFrac=${identity.formatTopFrac()} (waitMs=$waitMs)"
            )
            stopFbPendingCycle()
            return
        }

        // Track continuous 300ms identity stability
        val currentStable = fbStableIdentity
        if (currentStable == null || currentStable.normalizedKey() != identity.normalizedKey()) {
            fbStableIdentity = identity
            fbStableSinceMs = now
            if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount(
                    "fb skipped: identity timeout (kept changing) | author=${identity.author} | " +
                        "authorPattern=${identity.authorPattern} | caption=${identity.captionStatusLabel()} | " +
                        "key=${identity.normalizedKey()} | topFrac=${identity.formatTopFrac()} (stableMs=0, waitMs=$waitMs)"
                )
                stopFbPendingCycle()
            }
            return
        }

        val stableMs = now - fbStableSinceMs
        if (stableMs >= FacebookReelsConfig.IDENTITY_STABILITY_MS) {
            val sinceLastCount = now - lastFbCountTimeMs
            if (sinceLastCount < FacebookReelsConfig.COUNT_COOLDOWN_MS) {
                if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                    logReelCount(
                        "fb skipped: cooldown (${sinceLastCount}ms < ${FacebookReelsConfig.COUNT_COOLDOWN_MS}ms) | " +
                            "authorPattern=${identity.authorPattern} | key=${identity.normalizedKey()} " +
                            "(stableMs=$stableMs, waitMs=$waitMs)"
                    )
                    stopFbPendingCycle()
                }
                return
            }

            commitFbReelCount(
                identity = identity,
                coreActionRoleCount = snapshot.rightColumn.coreActionRoleCount,
                packageName = effectivePkg,
                now = now,
                stableMs = stableMs,
                waitMs = waitMs,
                reason = fbPendingReason
            )
        } else if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS + FacebookReelsConfig.IDENTITY_STABILITY_MS) {
            logReelCount(
                "fb skipped: stability timeout | authorPattern=${identity.authorPattern} | " +
                    "key=${identity.normalizedKey()} (stableMs=$stableMs, waitMs=$waitMs)"
            )
            stopFbPendingCycle()
        }
    }

    private fun commitFbReelCount(
        identity: FbReelIdentity,
        coreActionRoleCount: Int,
        packageName: String,
        now: Long,
        stableMs: Long,
        waitMs: Long,
        reason: String
    ) {
        expireFbIdentityHistoryIfNeeded(now)
        recordRecentFbIdentity(identity)
        lastCountedFbReelIdentity = identity
        lastFbCountTimeMs = now
        stopFbPendingCycle()
        updateLastScrollTime()

        logReelCount(
            "fb counted: author=${identity.author} | authorPattern=${identity.authorPattern} | " +
                "caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | " +
                "topFrac=${identity.formatTopFrac()} | coreRoles=$coreActionRoleCount/3 " +
                "(stableMs=$stableMs, waitMs=$waitMs) | reason=$reason"
        )
        incrementCountForPackage(packageName)
        checkFbDailyLimitIfNeeded(packageName)
    }

    private fun expireFbIdentityHistoryIfNeeded(now: Long) {
        if (lastFbCountTimeMs > 0L &&
            now - lastFbCountTimeMs >= FacebookReelsConfig.IDENTITY_HISTORY_EXPIRE_MS &&
            (fbRecentCountedIdentities.isNotEmpty() || lastCountedFbReelIdentity != null)
        ) {
            fbRecentCountedIdentities.clear()
            lastCountedFbReelIdentity = null
        }
    }

    private fun recordRecentFbIdentity(identity: FbReelIdentity) {
        val key = identity.normalizedKey()
        val iter = fbRecentCountedIdentities.iterator()
        while (iter.hasNext()) {
            if (iter.next().normalizedKey() == key) {
                iter.remove()
            }
        }
        fbRecentCountedIdentities.addLast(identity)
        while (fbRecentCountedIdentities.size > FacebookReelsConfig.RECENT_IDENTITY_HISTORY_SIZE) {
            fbRecentCountedIdentities.removeFirst()
        }
    }

    private fun tryRefineLateFbCaption(candidate: FbReelIdentity, now: Long): Boolean {
        val last = lastCountedFbReelIdentity ?: return false
        if (now - lastFbCountTimeMs > FacebookReelsConfig.LATE_CAPTION_WINDOW_MS) return false
        if (!last.author.equals(candidate.author, ignoreCase = true)) return false

        // Late caption arrived for same author within 1s (previously author-only, or caption briefly vanished)
        if (last.captionPart.isEmpty() && candidate.captionPart.isNotEmpty()) {
            lastCountedFbReelIdentity = candidate
            if (fbRecentCountedIdentities.isNotEmpty() &&
                fbRecentCountedIdentities.last().normalizedKey() == last.normalizedKey()
            ) {
                fbRecentCountedIdentities.removeLast()
                fbRecentCountedIdentities.addLast(candidate)
            } else {
                recordRecentFbIdentity(candidate)
            }
            return true
        }
        if (last.captionPart.isNotEmpty() && candidate.captionPart.isEmpty()) {
            // Caption temporarily dropped on same author within 1s — do not double-count
            return true
        }
        return false
    }

    private fun isInRecentFbIdentities(candidate: FbReelIdentity): Boolean {
        val key = candidate.normalizedKey()
        return fbRecentCountedIdentities.any { existing ->
            existing.normalizedKey() == key
        }
    }

    private fun checkFbDailyLimitIfNeeded(packageName: String) {
        if (cachedDailyProtectionEnabled && cachedTodayTotal >= cachedDailyGoal) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            showLimitReachedToast(packageName)
        }
    }

    private fun resetFbReelsRuntimeState(
        preserveLastCountedIdentity: Boolean,
        reason: String
    ) {
        val wasActive = fbReelsState == ReelsState.ACTIVE
        fbInForeground = false
        stopFbPendingCycle()
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        fbIsFrozen = false
        fbReelsState = ReelsState.INACTIVE
        updateFbReelsActive(false)
        resetFbOverlayTracking()
        if (!preserveLastCountedIdentity) {
            lastCountedFbReelIdentity = null
            fbRecentCountedIdentities.clear()
        }
        if (wasActive) {
            logReelCount("fb state ACTIVE -> INACTIVE ($reason)")
        }
    }

    // =========================================================================
    // AUTHORITATIVE COUNTER INCREMENT, DAILY GOAL, VIBRATION & ROAST ALERTS
    // =========================================================================

    private fun incrementCountForPackage(packageName: String) {
        val platformName = when {
            packageName.contains("instagram", ignoreCase = true) -> "instagram"
            packageName.contains("youtube", ignoreCase = true) -> "youtube"
            packageName.contains("facebook", ignoreCase = true) -> "facebook"
            else -> null
        }

        platformName?.let { platform ->
            serviceScope.launch {
                val repository = (applicationContext as ScrollApplication).repository
                repository.incrementScroll(platform)
                triggerVibration(45L) // Brief haptic feedback tick on scroll count!

                // Retrieve updated stats to check for roast triggers
                val todayScroll = repository.getTodayScrollFlow().first()
                if (todayScroll.total >= cachedDailyGoal) {
                    val overscrollCount = todayScroll.total - cachedDailyGoal
                    val now = System.currentTimeMillis()
                    // Limit notification rate to at most once every 20 minutes (no spamming)
                    if (overscrollCount > 0) {
                        if (now - lastRoastTime >= 20 * 60 * 1000L) {
                            lastRoastTime = now
                            triggerRoastNotification()
                        }
                    }
                }
            }
        }
    }

    private fun triggerRoastNotification() {
        val hour = com.example.utils.RoastMessages.currentHour()
        val bucket = com.example.utils.RoastMessages.bucketFor(hour)
        val roast = com.example.utils.RoastMessages.pickForHour(hour)
        logReelCount("Roast: bucket=$bucket hour=$hour")
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        val channelId = "scroll_guardian_alert_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "Scroly Reminders",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(this, Class.forName("com.example.MainActivity"))
        val pendingIntent = android.app.PendingIntent.getActivity(
            this, 0, intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setContentTitle(roast.title)
            .setContentText(roast.message)
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(roast.message))
            .setSmallIcon(com.example.R.mipmap.ic_launcher)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(999, notification)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        isServiceDestroyed = false
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            isScreenOn = pm?.isInteractive ?: true
        } catch (_: Exception) {
            isScreenOn = true
        }
        try {
            serviceInfo = serviceInfo?.apply {
                eventTypes = OverlayPlayerConfig.ACCESSIBILITY_EVENT_TYPES
                notificationTimeout = OverlayPlayerConfig.NOTIFICATION_TIMEOUT_MS
                flags = (flags or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS) and
                    AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS.inv() and
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS.inv()
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error configuring AccessibilityServiceInfo", e)
        }
        observePreferencesAndStats()
        if (!isScreenReceiverRegistered) {
            try {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                }
                registerReceiver(screenOffReceiver, filter)
                isScreenReceiverRegistered = true
            } catch (e: Exception) {
                Log.e(TAG_SERVICE, "Error registering screen on/off receiver", e)
            }
        }
    }

    private fun observePreferencesAndStats() {
        val repository = (applicationContext as ScrollApplication).repository
        serviceScope.launch {
            repository.preferencesManager.dailyGoalFlow.collect { goal ->
                cachedDailyGoal = goal
                updateDailyGoal(goal)
            }
        }
        serviceScope.launch {
            repository.preferencesManager.dailyProtectionEnabledFlow.collect { enabled ->
                cachedDailyProtectionEnabled = enabled
                updateDailyProtectionEnabled(enabled)
            }
        }
        serviceScope.launch {
            repository.preferencesManager.vibrationsEnabledFlow.collect { enabled ->
                cachedVibrationsEnabled = enabled
            }
        }
        serviceScope.launch {
            repository.preferencesManager.focusModeEnabledFlow.collect { enabled ->
                val turnedOn = enabled && !cachedFocusModeEnabled
                cachedFocusModeEnabled = enabled
                if (turnedOn) {
                    val activePlatform = when {
                        _overlayInstaReelsActive.value || reelsState == ReelsState.ACTIVE ||
                            (isSameSupportedPlatform(_currentApp.value, InstagramReelsConfig.PACKAGE_NAME) && instaOverlayPresentSinceMs != null) ->
                            SocialPlatform.INSTAGRAM
                        _overlayYtShortsActive.value || ytShortsState == ReelsState.ACTIVE ||
                            (isSameSupportedPlatform(_currentApp.value, YouTubeShortsConfig.PACKAGE_NAME) && ytOverlayPresentSinceMs != null) ->
                            SocialPlatform.YOUTUBE
                        _overlayFbReelsActive.value || fbReelsState == ReelsState.ACTIVE ||
                            (isSameSupportedPlatform(_currentApp.value, FacebookReelsConfig.PACKAGE_MAIN) && fbOverlayPresentSinceMs != null) ->
                            SocialPlatform.FACEBOOK
                        else -> null
                    }
                    if (activePlatform != null) {
                        enforceFocusModeIfNeeded(activePlatform)
                    }
                }
            }
        }
        serviceScope.launch {
            repository.getTodayScrollFlow().collect { scroll ->
                cachedTodayTotal = scroll.total
                updateTodayTotal(scroll.total)
            }
        }
    }

    private fun showLimitReachedToast(packageName: String) {
        val appName = when {
            packageName.contains("instagram", ignoreCase = true) -> "Instagram"
            packageName.contains("youtube", ignoreCase = true) -> "YouTube"
            packageName.contains("facebook", ignoreCase = true) -> "Facebook"
            else -> "Social App"
        }
        android.widget.Toast.makeText(
            applicationContext,
            "⚠️ Scroll Limit Reached! Guardian Shield blocked $appName.",
            android.widget.Toast.LENGTH_LONG
        ).show()
        triggerVibration(500L) // Strong 500ms vibration on block
    }

    private fun triggerVibration(duration: Long) {
        if (!cachedVibrationsEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }

            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        android.os.VibrationEffect.createOneShot(
                            duration,
                            android.os.VibrationEffect.DEFAULT_AMPLITUDE
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(duration)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error triggering vibration", e)
        }
    }

    private fun startMonitoringService() {
        try {
            val intent = Intent(this, ScrollForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error starting monitoring service", e)
        }
    }

    private fun stopMonitoringService() {
        try {
            val intent = Intent(this, ScrollForegroundService::class.java)
            stopService(intent)
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error stopping monitoring service", e)
        }
    }

    private fun scheduleServiceStop() {
        serviceStopJob?.cancel()
        serviceStopJob = serviceScope.launch {
            delay(1500)
            stopMonitoringService()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        isServiceDestroyed = true
        if (activeInstance === this) {
            activeInstance = null
        }
        stopDetectionLoop()
        foregroundHintPkg = ""
        overlayGuardNullTicks = 0
        overlayGuardFirstNullMs = 0L
        resetInstaOverlayTracking()
        resetYtOverlayTracking()
        resetFbOverlayTracking()
        countdownDumpJob?.cancel()
        countdownDumpJob = null
        _countdownRemainingSeconds.value = null
        _countdownCommentsMode.value = false
        _countdownFacebookMode.value = false
        if (isScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
            }
            isScreenReceiverRegistered = false
        }
        resetReelsRuntimeState(preserveLastCountedIdentity = false)
        resetYtShortsRuntimeState(preserveLastCountedIdentity = false, reason = "service_destroyed")
        resetFbReelsRuntimeState(preserveLastCountedIdentity = false, reason = "service_destroyed")
        stopMonitoringService()
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG_OVERLAY_GUARD = "OverlayGuard"
        private const val TAG_TREE_DUMP = "TreeDump"
        private const val TAG_REEL_COUNT = "ReelCount"
        private const val TAG_SERVICE = "ScrollService"
        private const val FOCUS_BLOCK_THROTTLE_MS = 1500L

        @Volatile
        private var activeInstance: ScrollAccessibilityService? = null

        private val _focusBlockEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val focusBlockEvent: SharedFlow<String> = _focusBlockEvent.asSharedFlow()

        private val _currentApp = MutableStateFlow("")
        val currentApp: StateFlow<String> = _currentApp.asStateFlow()

        private val _isYtShortsActive = MutableStateFlow(false)
        val isYtShortsActive: StateFlow<Boolean> = _isYtShortsActive.asStateFlow()

        private val _isInstaReelsActive = MutableStateFlow(false)
        val isInstaReelsActive: StateFlow<Boolean> = _isInstaReelsActive.asStateFlow()

        private val _isFbReelsActive = MutableStateFlow(false)
        val isFbReelsActive: StateFlow<Boolean> = _isFbReelsActive.asStateFlow()

        // Dedicated overlay visibility flags (300ms stable show, 2 consecutive misses ~200ms hide)
        private val _overlayYtShortsActive = MutableStateFlow(false)
        val overlayYtShortsActive: StateFlow<Boolean> = _overlayYtShortsActive.asStateFlow()

        private val _overlayInstaReelsActive = MutableStateFlow(false)
        val overlayInstaReelsActive: StateFlow<Boolean> = _overlayInstaReelsActive.asStateFlow()

        private val _overlayFbReelsActive = MutableStateFlow(false)
        val overlayFbReelsActive: StateFlow<Boolean> = _overlayFbReelsActive.asStateFlow()

        private val _todayTotal = MutableStateFlow(0)
        val todayTotal: StateFlow<Int> = _todayTotal.asStateFlow()

        private val _dailyGoal = MutableStateFlow(200)
        val dailyGoal: StateFlow<Int> = _dailyGoal.asStateFlow()

        private val _dailyProtectionEnabled = MutableStateFlow(true)
        val dailyProtectionEnabled: StateFlow<Boolean> = _dailyProtectionEnabled.asStateFlow()

        private val _lastScrollTime = MutableStateFlow(System.currentTimeMillis())
        val lastScrollTime: StateFlow<Long> = _lastScrollTime.asStateFlow()

        // Debug TreeDump controls (toggled from Settings -> System Diagnostics)
        private val _treeDumpEnabled = MutableStateFlow(false)
        val treeDumpEnabled: StateFlow<Boolean> = _treeDumpEnabled.asStateFlow()

        private val _countdownRemainingSeconds = MutableStateFlow<Int?>(null)
        val countdownRemainingSeconds: StateFlow<Int?> = _countdownRemainingSeconds.asStateFlow()

        private val _countdownCommentsMode = MutableStateFlow(false)
        val countdownCommentsMode: StateFlow<Boolean> = _countdownCommentsMode.asStateFlow()

        private val _countdownFacebookMode = MutableStateFlow(false)
        val countdownFacebookMode: StateFlow<Boolean> = _countdownFacebookMode.asStateFlow()

        fun setTreeDumpEnabled(enabled: Boolean) {
            _treeDumpEnabled.value = enabled
            Log.d(TAG_TREE_DUMP, "TreeDump continuous toggle set to: $enabled")
        }

        fun startCountdownTreeDump(commentsOpen: Boolean = false): Boolean {
            val service = activeInstance ?: return false
            Log.d(
                TAG_TREE_DUMP,
                "Starting 10s countdown TreeDump (commentsOpen=$commentsOpen)"
            )
            service.startCountdownDumpInternal(commentsOpen = commentsOpen, facebookOnly = false)
            return true
        }

        fun startFacebookCountdownTreeDump(): Boolean {
            val service = activeInstance ?: return false
            Log.d(
                TAG_TREE_DUMP,
                "Starting 10s countdown TreeDump (Facebook)"
            )
            service.startCountdownDumpInternal(commentsOpen = false, facebookOnly = true)
            return true
        }

        fun updateCurrentApp(pkg: String) {
            _currentApp.value = pkg
        }

        fun updateYtShortsActive(active: Boolean) {
            _isYtShortsActive.value = active
        }

        fun updateInstaReelsActive(active: Boolean) {
            _isInstaReelsActive.value = active
        }

        fun updateFbReelsActive(active: Boolean) {
            _isFbReelsActive.value = active
        }

        fun updateOverlayYtShortsActive(active: Boolean) {
            _overlayYtShortsActive.value = active
        }

        fun updateOverlayInstaReelsActive(active: Boolean) {
            _overlayInstaReelsActive.value = active
        }

        fun updateOverlayFbReelsActive(active: Boolean) {
            _overlayFbReelsActive.value = active
        }

        fun updateLastScrollTime() {
            _lastScrollTime.value = System.currentTimeMillis()
        }

        fun updateTodayTotal(total: Int) {
            _todayTotal.value = total
        }

        fun updateDailyGoal(goal: Int) {
            _dailyGoal.value = goal
        }

        fun updateDailyProtectionEnabled(enabled: Boolean) {
            _dailyProtectionEnabled.value = enabled
        }
    }
}
