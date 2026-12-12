package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.ScrollApplication
import com.example.utils.DebugLogManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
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

    private data class ReelsLayoutSnapshot(
        val isReelsLayout: Boolean,
        val hasBottomLeftCreator: Boolean,
        val hasRightActionColumn: Boolean,
        val hasVisibleEditText: Boolean = false,
        val hasExcludedScreenId: Boolean = false,
        val isTransitioning: Boolean,
        val identity: ReelIdentity,
        val debugReason: String
    )

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val fileLogDispatcher = Dispatchers.IO.limitedParallelism(1)

    // Cached configurations for zero-latency enforcement checks
    private var cachedDailyGoal = 200
    private var cachedTodayTotal = 0
    private var cachedDailyProtectionEnabled = false
    private var cachedVibrationsEnabled = true
    private var lastRoastTime = 0L

    // Scroll coordinate tracking for pre-API 30 vertical scroll fallback
    private var lastScrollEventY = -1
    private var lastScrollEventX = -1
    private var lastScrollFromIndex = -1
    private var lastScrollToIndex = -1

    // Instagram Reels state machine
    private var reelsState: ReelsState = ReelsState.INACTIVE
    private var reelsPresentSinceMs: Long? = null
    private var reelsMissingSinceMs: Long? = null
    private var pendingActiveJob: Job? = null
    private var pendingInactiveJob: Job? = null
    private var pendingIdentityJob: Job? = null
    private var pendingIdentityCandidate: ReelIdentity? = null
    private var pendingInitialReelCount = false

    // Instagram Reels counting & duplicate protection
    private var lastCountedReelIdentity: ReelIdentity? = null
    private var lastInstagramCountTimeMs = 0L
    private var lastFingerSwipeScrollTimeMs = 0L
    private var hasUnconsumedFingerSwipe = false
    private var lastTreeScanTimeMs = 0L

    // Debug TreeDump & ReelCount file-log state
    private var lastTreeDumpTimeMs = 0L
    private var lastNonReelsReasonLogTimeMs = 0L
    private var countdownDumpJob: Job? = null

    private var serviceStopJob: Job? = null

    // YouTube Shorts state machine & counting (reel_recycler + right-side vertical column fingerprint)
    private var ytShortsState: ReelsState = ReelsState.INACTIVE
    private var ytPresentSinceMs: Long? = null
    private var ytMissingSinceMs: Long? = null
    private var ytPendingActiveJob: Job? = null
    private var ytPendingInactiveJob: Job? = null

    // BUG 1: Active 100ms Handler polling during PENDING (does not rely on accessibility events arriving)
    private val ytPollHandler = Handler(Looper.getMainLooper())
    private var ytPendingCount = false
    private var ytPendingStartedAtMs = 0L
    private var ytPendingReason = ""
    private var ytStableIdentity: YtShortIdentity? = null
    private var ytStableSinceMs = 0L
    private val ytPendingPollRunnable = object : Runnable {
        override fun run() {
            pollYtPendingIdentity()
        }
    }

    // Last 3 counted YouTube Short identities (duplicate protection)
    private val ytRecentCountedIdentities = ArrayDeque<YtShortIdentity>()
    private var lastCountedYtShortIdentity: YtShortIdentity? = null
    private var lastYtCountTimeMs = 0L
    private var lastYtScrollHintTimeMs = 0L
    private var lastYtTreeScanTimeMs = 0L
    private var lastYtNonShortsReasonLogTimeMs = 0L

    // Legacy YouTube Shorts cache fields (kept intact for reference)
    private var lastYtShortsCheckTime = 0L
    private var cachedIsYtShorts = false

    // Facebook Reels state machine & background HandlerThread worker (com.facebook.katana & com.facebook.lite)
    private val fbWorkerLock = Any()
    private var fbWorkerThread: HandlerThread? = null
    private var fbWorkerHandler: Handler? = null
    @Volatile
    private var isServiceDestroyed = false
    @Volatile
    private var fbInForeground = false
    @Volatile
    private var fbReelsState: ReelsState = ReelsState.INACTIVE
    private var fbIsFrozen = false
    private var fbPresentSinceMs: Long? = null
    private var fbMissingSinceMs: Long? = null
    private var fbActivePackageName: String = FacebookReelsConfig.PACKAGE_MAIN

    // Facebook Reels PENDING 100ms polling & stability state (accessed strictly on fbWorkerHandler)
    private var fbPendingCount = false
    private var fbPendingStartedAtMs = 0L
    private var fbPendingReason = ""
    private var fbStableIdentity: FbReelIdentity? = null
    private var fbStableSinceMs = 0L
    private val fbRecentCountedIdentities = ArrayDeque<FbReelIdentity>()
    private var lastCountedFbReelIdentity: FbReelIdentity? = null
    private var lastFbCountTimeMs = 0L
    private var lastFbTreeScanTimeMs = 0L
    private var lastFbNonReelsReasonLogTimeMs = 0L

    private var fbPendingEventEvalRunnable: Runnable? = null
    private val fbActiveCheckRunnable = Runnable { verifyFbActiveDebounceOnWorker() }
    private val fbInactiveCheckRunnable = Runnable { verifyFbInactiveDebounceOnWorker() }
    private val fbPendingPollRunnable = object : Runnable {
        override fun run() {
            pollFbPendingIdentityOnWorker()
        }
    }

    // Separate overlay visibility tracking (show after 300ms stable, hide after 2 consecutive misses ~200ms)
    private var instaOverlayPresentSinceMs: Long? = null
    private var instaOverlayPendingShowJob: Job? = null
    private var instaOverlayMissCount = 0
    private var instaOverlayFirstMissMs = 0L
    private var instaOverlayLastMissMs = 0L

    private var ytOverlayPresentSinceMs: Long? = null
    private var ytOverlayPendingShowJob: Job? = null
    private var ytOverlayMissCount = 0
    private var ytOverlayFirstMissMs = 0L
    private var ytOverlayLastMissMs = 0L

    @Volatile
    private var fbOverlayPresentSinceMs: Long? = null
    @Volatile
    private var fbOverlayMissCount = 0
    @Volatile
    private var fbOverlayFirstMissMs = 0L
    @Volatile
    private var fbOverlayLastMissMs = 0L
    private val fbOverlayShowRunnable = Runnable { verifyFbOverlayShowOnWorker() }

    // Screen-off receiver to reset active Reels & Shorts state while preserving last counted identities
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                logReelCount("screen off -> resetting IG Reels, YT Shorts & FB Reels state to INACTIVE (preserving lastCountedIdentity)")
                hideAllOverlays(reason = "screen_off")
                resetReelsRuntimeState(preserveLastCountedIdentity = true)
                resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "screen_off")
                scheduleResetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "screen_off")
            }
        }
    }
    private var isScreenReceiverRegistered = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) return

        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val isWindowsChanged = eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED

        var packageName = event.packageName?.toString() ?: ""
        if (packageName.isEmpty() && isWindowsChanged) {
            packageName = getForegroundPackageName()
        }
        if (packageName.isEmpty()) return

        // Our own floating counter fires accessibility events every time its number changes.
        // Never treat them as "user switched app". Only our own Activity opening counts as leaving.
        if (packageName == applicationContext.packageName) {
            val isOwnActivityOpened = isWindowStateChanged &&
                    event.className?.toString()?.endsWith("Activity") == true
            if (!isOwnActivityOpened) return
        }

        val isInstagram = packageName.equals(InstagramReelsConfig.PACKAGE_NAME, ignoreCase = true) ||
                packageName.contains("instagram", ignoreCase = true)
        val isYouTube = packageName.contains("youtube", ignoreCase = true)
        val isFacebook = FacebookReelsConfig.isSupportedFacebookPackage(packageName)
        val isSupported = isInstagram || isYouTube || isFacebook

        if (isSupported) {
            val rootPkg = getActiveWindowPackageName()
            if (rootPkg.isNotEmpty() &&
                !isSupportedSocialPackage(rootPkg) &&
                !rootPkg.contains("inputmethod", ignoreCase = true)
            ) {
                // Active window is Launcher / SystemUI / another app: ignore stray background events
                val leaveReason = if (isHomeOrRecentsPackage(rootPkg) ||
                    rootPkg.contains("systemui", ignoreCase = true)
                ) "home" else "other_app"
                if (isSupportedSocialPackage(_currentApp.value) || hasAnyVisibleOverlay()) {
                    onLeftSupportedApps(rootPkg, reason = leaveReason)
                }
                return
            }

            val alreadyCurrentPlatform = isSameSupportedPlatform(_currentApp.value, packageName)
            val canSetCurrentApp = isWindowStateChanged ||
                    isWindowsChanged ||
                    isSameSupportedPlatform(rootPkg, packageName)
            if (!alreadyCurrentPlatform && !canSetCurrentApp) {
                return
            }

            serviceStopJob?.cancel()
            if (canSetCurrentApp) {
                updateCurrentApp(packageName)
            }
            startMonitoringService()
            if (hasAnyVisibleOverlay()) {
                ensureLeaveWatchdog()
            }
        } else {
            val isSystemUiPkg = packageName.contains("systemui", ignoreCase = true)
            val isInputMethodPkg = packageName.contains("inputmethod", ignoreCase = true)
            val isLauncherOrRecents = isHomeOrRecentsPackage(packageName) || isSystemUiPkg

            // Do not let keyboard events or non-window status-bar content updates disrupt active Reels state
            if (isInputMethodPkg || (isSystemUiPkg && !isWindowStateChanged && !isWindowsChanged)) {
                return
            }

            // Skip the "activeWindowPkg is youtube/facebook -> return" guard on Launcher & SystemUI (Home/Recents)
            // and on non-transient app window transitions, so Home/Recents/App switch hides immediately.
            val isWindowTransition = isWindowStateChanged || isWindowsChanged
            val skipActiveWindowGuard = isLauncherOrRecents ||
                    (isWindowTransition && !isTransientOverlayPackage(packageName))
            if (!skipActiveWindowGuard && (
                packageName == applicationContext.packageName ||
                ytShortsState == ReelsState.ACTIVE ||
                ytPresentSinceMs != null ||
                fbReelsState == ReelsState.ACTIVE ||
                fbInForeground
            )) {
                val activeWindowPkg = getActiveWindowPackageName()
                if (activeWindowPkg.contains("youtube", ignoreCase = true) ||
                    FacebookReelsConfig.isSupportedFacebookPackage(activeWindowPkg)
                ) {
                    return
                }
            }

            // On TYPE_WINDOW_STATE_CHANGED / TYPE_WINDOWS_CHANGED for non-supported packages,
            // immediately update currentApp and clear all 3 overlay flags.
            val hideReason = if (isLauncherOrRecents) "home" else "other_app"
            updateCurrentApp(packageName)
            hideAllOverlays(reason = hideReason)
            resetReelsRuntimeState(preserveLastCountedIdentity = true)
            resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$packageName")
            updateYtShortsActive(false)
            scheduleResetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$packageName")

            if (isWindowStateChanged) {
                val isIgnoredPkg = isSystemUiPkg ||
                        isInputMethodPkg ||
                        packageName.contains("android", ignoreCase = true) ||
                        packageName.contains("launcher", ignoreCase = true)
                if (!isIgnoredPkg) {
                    scheduleServiceStop()
                }
            }
            return
        }

        // =====================================================================
        // YOUTUBE SHORTS — LAYOUT FINGERPRINT STATE MACHINE & COUNTING
        // =====================================================================
        if (isYouTube) {
            resetInstaOverlayTracking()
            resetFbOverlayTracking()
            resetReelsRuntimeState(preserveLastCountedIdentity = true)
            scheduleResetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_youtube")
            handleYouTubeAccessibilityEvent(event)
            return
        }

        // =====================================================================
        // FACEBOOK REELS — GEOMETRY FINGERPRINT STATE MACHINE & 100ms POLLING
        // (com.facebook.katana & com.facebook.lite, background HandlerThread)
        // =====================================================================
        if (isFacebook) {
            fbInForeground = true
            resetInstaOverlayTracking()
            resetYtOverlayTracking()
            resetReelsRuntimeState(preserveLastCountedIdentity = true)
            resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_facebook")
            updateYtShortsActive(false)
            handleFacebookAccessibilityEvent(event, packageName)
            return
        }

        // =====================================================================
        // INSTAGRAM REELS ONLY — STATE MACHINE & COUNTING
        // =====================================================================
        resetYtOverlayTracking()
        resetFbOverlayTracking()
        resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_instagram")
        updateYtShortsActive(false)
        scheduleResetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_instagram")

        // Throttle tree inspection on rapid content-change bursts, but never skip scroll/window transitions.
        val now = System.currentTimeMillis()
        val isScrollEvent = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isHighPriorityEvent = isWindowStateChanged || isScrollEvent
        if (!isHighPriorityEvent && now - lastTreeScanTimeMs < InstagramReelsConfig.TREE_SCAN_MIN_INTERVAL_MS) {
            return
        }
        lastTreeScanTimeMs = now

        val root = obtainActiveRoot(event)
        if (root == null) {
            if (isScrollEvent) {
                logScrollEventSkippedNullRoot(event)
            } else {
                updateInstaOverlayOnSnapshot(isMatched = false, isScrollEvent = false, now = now)
            }
            handleLayoutMissing(now, "null rootInActiveWindow")
            return
        }

        try {
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = inspectInstagramReelsLayout(root, screenW, screenH)

            if (isScrollEvent) {
                handleInstagramScrollEvent(event, snapshot)
            }

            // STEP 1: On-demand TreeDump when Instagram Reels is open
            maybeTriggerTreeDump(root, snapshot)

            // Separate overlay visibility tracker (300ms stable show, 2 consecutive misses ~200ms hide)
            if (isWindowStateChanged && !snapshot.isReelsLayout && _overlayInstaReelsActive.value) {
                resetInstaOverlayTracking()
                logReelCount("overlay hide (app=instagram, reason=left_reels, ms=0)")
            } else {
                updateInstaOverlayOnSnapshot(
                    isMatched = snapshot.isReelsLayout,
                    isScrollEvent = isScrollEvent,
                    now = now
                )
            }

            // STEP 2: Feed layout fingerprint snapshot into Reels state machine
            processReelsStateMachine(snapshot, now)
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error processing Instagram accessibility tree", e)
        } finally {
            safeRecycle(root)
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

    private fun captureCountdownDumpIfSupportedApp(reason: String, facebookOnly: Boolean = false) {
        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        val rootPkg = try { liveRoot?.packageName?.toString() ?: "" } catch (_: Exception) { "" }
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

        if (liveRoot != null && isSupportedDumpPkg) {
            try {
                dumpAccessibilityTree(liveRoot, reason)
            } finally {
                safeRecycle(liveRoot)
            }
        } else {
            safeRecycle(liveRoot)
            val expectedLabel = if (facebookOnly) "Facebook" else "Instagram, YouTube, or Facebook"
            Log.d(
                TAG_TREE_DUMP,
                "Countdown dump skipped ($reason): current package is not $expectedLabel (rootPkg=$rootPkg, currentApp=${_currentApp.value})"
            )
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
                debugReason = "invalid screen dimensions"
            )
        }

        val profileCandidates = ArrayList<NodeCandidate>()
        val usernameCandidates = ArrayList<NodeCandidate>()
        val captionCandidates = ArrayList<NodeCandidate>()
        val rightColumnCandidates = ArrayList<NodeCandidate>()

        val exactLikeFound = BooleanArray(1)
        val exactCommentFound = BooleanArray(1)
        val exactShareFound = BooleanArray(1)
        val hasVisibleEditText = BooleanArray(1)
        val hasExcludedId = BooleanArray(1)

        collectLayoutCandidates(
            node = root,
            screenW = screenW,
            screenH = screenH,
            profileCandidates = profileCandidates,
            usernameCandidates = usernameCandidates,
            captionCandidates = captionCandidates,
            rightColumnCandidates = rightColumnCandidates,
            exactLikeFound = exactLikeFound,
            exactCommentFound = exactCommentFound,
            exactShareFound = exactShareFound,
            hasVisibleEditText = hasVisibleEditText,
            hasExcludedId = hasExcludedId
        )

        if (hasExcludedId[0]) {
            return ReelsLayoutSnapshot(
                isReelsLayout = false,
                hasBottomLeftCreator = false,
                hasRightActionColumn = false,
                hasVisibleEditText = hasVisibleEditText[0],
                hasExcludedScreenId = true,
                isTransitioning = false,
                identity = ReelIdentity("", ""),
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
                isTransitioning = false,
                identity = ReelIdentity("", ""),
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

        val reason = when {
            !hasBottomLeftCreator && !hasRightActionColumn -> "missing bottom-left creator & right column"
            !hasBottomLeftCreator -> "missing bottom-left username+avatar"
            !hasRightActionColumn -> "missing right-side vertical action column"
            isTransitioning -> "transitioning (${distinctUsernames.size} usernames visible)"
            else -> "Reels layout matched"
        }

        return ReelsLayoutSnapshot(
            isReelsLayout = isReelsLayout,
            hasBottomLeftCreator = hasBottomLeftCreator,
            hasRightActionColumn = hasRightActionColumn,
            hasVisibleEditText = hasVisibleEditText[0],
            hasExcludedScreenId = false,
            isTransitioning = isTransitioning,
            identity = identity,
            debugReason = reason
        )
    }

    private fun collectLayoutCandidates(
        node: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        profileCandidates: MutableList<NodeCandidate>,
        usernameCandidates: MutableList<NodeCandidate>,
        captionCandidates: MutableList<NodeCandidate>,
        rightColumnCandidates: MutableList<NodeCandidate>,
        exactLikeFound: BooleanArray,
        exactCommentFound: BooleanArray,
        exactShareFound: BooleanArray,
        hasVisibleEditText: BooleanArray,
        hasExcludedId: BooleanArray
    ) {
        if (hasExcludedId[0]) return

        try {
            val isVisible = try { node.isVisibleToUser } catch (_: Exception) { false }
            val cls = try { node.className?.toString() ?: "" } catch (_: Exception) { "" }
            val viewId = try { node.viewIdResourceName ?: "" } catch (_: Exception) { "" }

            if (isVisible) {
                if (viewId.isNotEmpty() && viewId in InstagramReelsConfig.EXCLUDED_SCREEN_VIEW_IDS) {
                    hasExcludedId[0] = true
                    return
                }
                if (cls.contains("EditText", ignoreCase = true)) {
                    hasVisibleEditText[0] = true
                    return
                }

                val rect = Rect()
                node.getBoundsInScreen(rect)
                val w = rect.width()
                val h = rect.height()

                if (w > 0 && h > 0 && rect.right > 0 && rect.bottom > 0 && rect.left < screenW && rect.top < screenH) {
                    val leftFrac = rect.left.toFloat() / screenW
                    val topFrac = rect.top.toFloat() / screenH
                    val rightFrac = rect.right.toFloat() / screenW
                    val bottomFrac = rect.bottom.toFloat() / screenH
                    val widthFrac = w.toFloat() / screenW
                    val heightFrac = h.toFloat() / screenH
                    val centerXFrac = (leftFrac + rightFrac) * 0.5f
                    val centerYFrac = (topFrac + bottomFrac) * 0.5f
                    val text = try { node.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                    val desc = try { node.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                    val tol = InstagramReelsConfig.POSITION_TOLERANCE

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

                    // 1. Profile icon candidate (bottom-left)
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
                            text.isEmpty() && (node.isClickable ||
                                    cls.contains("ImageView", ignoreCase = true) ||
                                    cls.contains("ImageButton", ignoreCase = true))
                        }
                        if (matchedProfile) {
                            profileCandidates.add(candidate)
                        }
                    }

                    // 2. Username candidate (bottom-left)
                    // Real Instagram username is a Button (not TextView). When USERNAME_VIEW_ID is set,
                    // match strictly by viewIdResourceName and ignore text/class heuristics.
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

                    // 3. Caption candidate (bottom-left)
                    // clips_caption_component itself has no text; caption lives in a descendant ViewGroup's
                    // contentDescription (or text). When CAPTION_VIEW_ID is set, match strictly by viewId.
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

                    // 4. Right-side action column candidates (Like / Comment / Share)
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

                        val isActionControl = node.isClickable ||
                                cls.contains("ImageView", ignoreCase = true) ||
                                cls.contains("ImageButton", ignoreCase = true) ||
                                cls.contains("Button", ignoreCase = true)
                        if (isActionControl) {
                            rightColumnCandidates.add(candidate)
                        }
                    }
                }
            }

            val childCount = try { node.childCount } catch (_: Exception) { 0 }
            for (i in 0 until childCount) {
                if (hasExcludedId[0]) return
                val child = try { node.getChild(i) } catch (_: Exception) { null }
                if (child != null) {
                    try {
                        collectLayoutCandidates(
                            node = child,
                            screenW = screenW,
                            screenH = screenH,
                            profileCandidates = profileCandidates,
                            usernameCandidates = usernameCandidates,
                            captionCandidates = captionCandidates,
                            rightColumnCandidates = rightColumnCandidates,
                            exactLikeFound = exactLikeFound,
                            exactCommentFound = exactCommentFound,
                            exactShareFound = exactShareFound,
                            hasVisibleEditText = hasVisibleEditText,
                            hasExcludedId = hasExcludedId
                        )
                    } finally {
                        safeRecycle(child)
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore individual node exceptions to continue traversal safely
        }
    }

    /**
     * Traverses descendants of clips_caption_component depth-first and returns the first non-empty
     * text or contentDescription found.
     */
    private fun extractFirstDescendantTextOrDesc(node: AccessibilityNodeInfo): String {
        val childCount = try { node.childCount } catch (_: Exception) { 0 }
        for (i in 0 until childCount) {
            val child = try { node.getChild(i) } catch (_: Exception) { null } ?: continue
            try {
                val childText = try { child.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                if (childText.isNotEmpty()) return childText
                val childDesc = try { child.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                if (childDesc.isNotEmpty()) return childDesc
                val nested = extractFirstDescendantTextOrDesc(child)
                if (nested.isNotEmpty()) return nested
            } finally {
                safeRecycle(child)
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
                clean == "sponsored" ||
                clean == "reels"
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

    private fun logScrollEventSkippedNullRoot(event: AccessibilityEvent) {
        val eventClass = event.className?.toString() ?: "null"
        val source = try { event.source } catch (_: Exception) { null }
        val sourceViewId = try { source?.viewIdResourceName ?: "" } catch (_: Exception) { "" }
        safeRecycle(source)
        val deltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) event.scrollDeltaY else -1
        logReelCount(
            "scroll: class=$eventClass | sourceId=${sourceViewId.ifEmpty { "null" }} | scrollDeltaY=$deltaY | reelsState=$reelsState | accepted=false (null rootInActiveWindow)"
        )
    }

    private fun handleInstagramScrollEvent(event: AccessibilityEvent, snapshot: ReelsLayoutSnapshot) {
        val eventClass = event.className?.toString() ?: "null"
        val source = try { event.source } catch (_: Exception) { null }
        val sourceViewId = try { source?.viewIdResourceName ?: "" } catch (_: Exception) { "" }
        safeRecycle(source)
        val deltaY = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) event.scrollDeltaY else -1

        val rejectReason: String? = when {
            snapshot.hasExcludedScreenId -> "excluded screen visible (comments/home feed)"
            InstagramReelsConfig.EXCLUDE_IF_EDIT_TEXT_VISIBLE && snapshot.hasVisibleEditText ->
                "EditText visible (input sheet)"
            !isRealScrollContainer(eventClass, sourceViewId) -> "not Reels pager/scroll container"
            !isVerticalScroll(event) -> "non-vertical scroll"
            reelsState != ReelsState.ACTIVE -> "reelsState is INACTIVE"
            else -> null
        }

        val accepted = rejectReason == null
        val detail = rejectReason ?: "swipe recorded (scroll event)"
        logReelCount(
            "scroll: class=$eventClass | sourceId=${sourceViewId.ifEmpty { "null" }} | scrollDeltaY=$deltaY | reelsState=$reelsState | accepted=$accepted ($detail)"
        )

        if (!accepted) return

        val now = System.currentTimeMillis()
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

    private fun isVerticalScroll(event: AccessibilityEvent): Boolean {
        val scrollX = event.scrollX
        val scrollY = event.scrollY
        val fromIdx = event.fromIndex
        val toIdx = event.toIndex

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dx = abs(event.scrollDeltaX)
            val dy = abs(event.scrollDeltaY)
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
            // Layout is present -> cancel any pending INACTIVE transition
            reelsMissingSinceMs = null
            pendingInactiveJob?.cancel()
            pendingInactiveJob = null

            when (reelsState) {
                ReelsState.INACTIVE -> {
                    val presentSince = reelsPresentSinceMs
                    if (presentSince == null) {
                        reelsPresentSinceMs = now
                        scheduleActiveTransitionCheck()
                    } else if (now - presentSince >= InstagramReelsConfig.ACTIVE_DEBOUNCE_MS) {
                        pendingActiveJob?.cancel()
                        pendingActiveJob = null
                        transitionToActive(snapshot)
                    }
                }
                ReelsState.ACTIVE -> {
                    handleActiveSnapshot(snapshot)
                }
            }
        } else {
            handleLayoutMissing(now, snapshot.debugReason)
        }
    }

    private fun handleLayoutMissing(now: Long, reason: String) {
        // Layout is missing -> cancel any pending ACTIVE transition and identity stability checks
        reelsPresentSinceMs = null
        pendingActiveJob?.cancel()
        pendingActiveJob = null
        pendingIdentityJob?.cancel()
        pendingIdentityJob = null
        pendingIdentityCandidate = null

        if (reelsState == ReelsState.ACTIVE) {
            val missingSince = reelsMissingSinceMs
            if (missingSince == null) {
                reelsMissingSinceMs = now
                scheduleInactiveTransitionCheck(reason)
            } else if (now - missingSince >= InstagramReelsConfig.INACTIVE_DEBOUNCE_MS) {
                pendingInactiveJob?.cancel()
                pendingInactiveJob = null
                transitionToInactive(reason)
            }
        }
    }

    private fun scheduleActiveTransitionCheck() {
        pendingActiveJob?.cancel()
        pendingActiveJob = serviceScope.launch {
            delay(InstagramReelsConfig.ACTIVE_DEBOUNCE_MS)
            val presentSince = reelsPresentSinceMs ?: return@launch
            if (reelsState != ReelsState.INACTIVE) return@launch
            if (System.currentTimeMillis() - presentSince < InstagramReelsConfig.ACTIVE_DEBOUNCE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return@launch
            try {
                if (liveRoot.packageName?.toString()?.contains("instagram", ignoreCase = true) != true) {
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                val liveSnapshot = inspectInstagramReelsLayout(liveRoot, w, h)
                if (liveSnapshot.isReelsLayout) {
                    transitionToActive(liveSnapshot)
                } else {
                    reelsPresentSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun scheduleInactiveTransitionCheck(reason: String) {
        pendingInactiveJob?.cancel()
        pendingInactiveJob = serviceScope.launch {
            delay(InstagramReelsConfig.INACTIVE_DEBOUNCE_MS)
            val missingSince = reelsMissingSinceMs ?: return@launch
            if (reelsState != ReelsState.ACTIVE) return@launch
            if (System.currentTimeMillis() - missingSince < InstagramReelsConfig.INACTIVE_DEBOUNCE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
            try {
                if (liveRoot == null ||
                    liveRoot.packageName?.toString()?.contains("instagram", ignoreCase = true) != true
                ) {
                    transitionToInactive(reason)
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                val liveSnapshot = inspectInstagramReelsLayout(liveRoot, w, h)
                if (!liveSnapshot.isReelsLayout) {
                    transitionToInactive(liveSnapshot.debugReason)
                } else {
                    reelsMissingSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun transitionToActive(snapshot: ReelsLayoutSnapshot) {
        reelsState = ReelsState.ACTIVE
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        hasUnconsumedFingerSwipe = false
        updateInstaReelsActive(true)
        updateLastScrollTime()
        logReelCount("state INACTIVE -> ACTIVE (identity=${snapshot.identity.normalizedKey()})")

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
        tryCountReel(snapshot.identity, CountTriggerReason.INACTIVE_TO_ACTIVE)
    }

    private fun transitionToInactive(reason: String) {
        if (reelsState == ReelsState.INACTIVE) return
        reelsState = ReelsState.INACTIVE
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        pendingInitialReelCount = false
        hasUnconsumedFingerSwipe = false
        pendingIdentityJob?.cancel()
        pendingIdentityJob = null
        pendingIdentityCandidate = null
        updateInstaReelsActive(false)
        if (_overlayInstaReelsActive.value) {
            resetInstaOverlayTracking()
            logReelCount("overlay hide (app=instagram, reason=left_reels, ms=0)")
        }
        logReelCount("state ACTIVE -> INACTIVE (reason=$reason; lastCountedIdentity preserved)")
    }

    private fun handleActiveSnapshot(snapshot: ReelsLayoutSnapshot) {
        if (snapshot.isTransitioning) {
            pendingIdentityJob?.cancel()
            pendingIdentityJob = null
            pendingIdentityCandidate = null
            logReelCount("skipped: swipe transition in progress (multiple creators visible)")
            return
        }

        val currentIdentity = snapshot.identity
        if (currentIdentity.isEmpty) {
            // Never count an empty identity
            return
        }

        // If this identity matches the last counted reel, no new reel to count
        if (lastCountedReelIdentity != null && currentIdentity.normalizedKey() == lastCountedReelIdentity!!.normalizedKey()) {
            pendingIdentityJob?.cancel()
            pendingIdentityJob = null
            pendingIdentityCandidate = null
            if (pendingInitialReelCount) {
                pendingInitialReelCount = false
                logReelCount("skipped: same identity (${currentIdentity.normalizedKey()})")
            }
            return
        }

        // Candidate identity differs from lastCountedReelIdentity:
        // Require it to stay stable for IDENTITY_STABILITY_MS (400ms) before counting.
        if (pendingIdentityCandidate != currentIdentity || pendingIdentityJob?.isActive != true) {
            pendingIdentityCandidate = currentIdentity
            scheduleIdentityStabilityCheck(currentIdentity)
        }
    }

    private fun scheduleIdentityStabilityCheck(candidate: ReelIdentity) {
        pendingIdentityJob?.cancel()
        pendingIdentityJob = serviceScope.launch {
            delay(InstagramReelsConfig.IDENTITY_STABILITY_MS)

            if (reelsState != ReelsState.ACTIVE) return@launch
            if (pendingIdentityCandidate != candidate) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return@launch
            try {
                if (liveRoot.packageName?.toString()?.contains("instagram", ignoreCase = true) != true) {
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                val liveSnapshot = inspectInstagramReelsLayout(liveRoot, w, h)

                if (!liveSnapshot.isReelsLayout || liveSnapshot.isTransitioning) {
                    logReelCount("skipped: identity did not stay stable (${liveSnapshot.debugReason})")
                    return@launch
                }

                val stableIdentity = liveSnapshot.identity
                if (stableIdentity.isEmpty) {
                    logReelCount("skipped: empty identity after stability wait")
                    return@launch
                }

                if (stableIdentity != candidate) {
                    // Identity changed again during the 400ms stability window; re-arm for the newer identity
                    pendingIdentityCandidate = stableIdentity
                    scheduleIdentityStabilityCheck(stableIdentity)
                    return@launch
                }

                val reason = if (pendingInitialReelCount) {
                    CountTriggerReason.INACTIVE_TO_ACTIVE
                } else {
                    CountTriggerReason.ACTIVE_SWIPE
                }
                pendingInitialReelCount = false
                pendingIdentityCandidate = null
                tryCountReel(stableIdentity, reason)
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    /**
     * Authoritative Instagram Reels count gate.
     * Enforces identity non-emptiness, duplicate protection, same-creator rules,
     * finger-swipe requirement, and cooldown before delegating to incrementCountForPackage().
     */
    private fun tryCountReel(identity: ReelIdentity, reason: CountTriggerReason) {
        val now = System.currentTimeMillis()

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
                lastCountedReelIdentity = identity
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
        lastCountedReelIdentity = identity
        lastInstagramCountTimeMs = now
        hasUnconsumedFingerSwipe = false
        updateLastScrollTime()

        logReelCount(
            "counted: new reel (reason=$reason, user=${identity.username}, caption='${identity.captionPart}')"
        )
        incrementCountForPackage(InstagramReelsConfig.PACKAGE_NAME)
    }

    private fun resetReelsRuntimeState(preserveLastCountedIdentity: Boolean) {
        pendingActiveJob?.cancel()
        pendingActiveJob = null
        pendingInactiveJob?.cancel()
        pendingInactiveJob = null
        pendingIdentityJob?.cancel()
        pendingIdentityJob = null
        pendingIdentityCandidate = null
        reelsPresentSinceMs = null
        reelsMissingSinceMs = null
        pendingInitialReelCount = false
        hasUnconsumedFingerSwipe = false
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
        }
    }

    private fun obtainActiveRoot(event: AccessibilityEvent): AccessibilityNodeInfo? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null }
        if (root != null) return root

        val source = try { event.source } catch (_: Exception) { null } ?: return null
        var current: AccessibilityNodeInfo = source
        while (true) {
            val parent = try { current.parent } catch (_: Exception) { null }
            if (parent != null) {
                if (current !== source) {
                    safeRecycle(current)
                }
                current = parent
            } else {
                break
            }
        }
        if (current !== source) {
            safeRecycle(source)
        }
        return current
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
    // YOUTUBE SHORTS LAYOUT-FINGERPRINT STATE MACHINE & COUNTING ENGINE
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

    /** Keyboard, status bar / notification shade, permission & share dialogs: not "leaving the app". */
    private fun isTransientOverlayPackage(pkg: String): Boolean =
        pkg == "android" ||
                pkg.contains("systemui", ignoreCase = true) ||
                pkg.contains("inputmethod", ignoreCase = true) ||
                pkg.contains("permissioncontroller", ignoreCase = true) ||
                pkg.contains("intentresolver", ignoreCase = true) ||
                pkg.contains("chooser", ignoreCase = true) ||
                pkg.startsWith("com.google.android.gms")

    private fun isSupportedSocialPackage(pkg: String): Boolean =
        pkg.contains("instagram", ignoreCase = true) ||
                pkg.contains("youtube", ignoreCase = true) ||
                FacebookReelsConfig.isSupportedFacebookPackage(pkg)

    private fun hasAnyVisibleOverlay(): Boolean =
        _overlayInstaReelsActive.value ||
                _overlayYtShortsActive.value ||
                _overlayFbReelsActive.value

    private fun isSameSupportedPlatform(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return when {
            a.contains("instagram", ignoreCase = true) && b.contains("instagram", ignoreCase = true) -> true
            a.contains("youtube", ignoreCase = true) && b.contains("youtube", ignoreCase = true) -> true
            FacebookReelsConfig.isSupportedFacebookPackage(a) && FacebookReelsConfig.isSupportedFacebookPackage(b) -> true
            else -> false
        }
    }

    private fun activeOverlayAppLabel(): String = buildList {
        if (_overlayInstaReelsActive.value) add("instagram")
        if (_overlayYtShortsActive.value) add("youtube")
        if (_overlayFbReelsActive.value) add("facebook")
    }.joinToString("+").ifEmpty {
        val cur = _currentApp.value
        when {
            cur.contains("instagram", ignoreCase = true) -> "instagram"
            cur.contains("youtube", ignoreCase = true) -> "youtube"
            FacebookReelsConfig.isSupportedFacebookPackage(cur) -> "facebook"
            else -> "none"
        }
    }

    private fun hideAllOverlays(reason: String, elapsedMs: Long = 0L) {
        val wasVisible = hasAnyVisibleOverlay()
        val appLabel = if (wasVisible) activeOverlayAppLabel() else "none"
        resetInstaOverlayTracking()
        resetYtOverlayTracking()
        resetFbOverlayTracking()
        if (wasVisible) {
            logReelCount("overlay hide (app=$appLabel, reason=$reason, ms=$elapsedMs)")
        }
    }

    private fun resetInstaOverlayTracking() {
        instaOverlayPresentSinceMs = null
        instaOverlayPendingShowJob?.cancel()
        instaOverlayPendingShowJob = null
        instaOverlayMissCount = 0
        instaOverlayFirstMissMs = 0L
        instaOverlayLastMissMs = 0L
        if (_overlayInstaReelsActive.value) {
            updateOverlayInstaReelsActive(false)
        }
    }

    private fun resetYtOverlayTracking() {
        ytOverlayPresentSinceMs = null
        ytOverlayPendingShowJob?.cancel()
        ytOverlayPendingShowJob = null
        ytOverlayMissCount = 0
        ytOverlayFirstMissMs = 0L
        ytOverlayLastMissMs = 0L
        if (_overlayYtShortsActive.value) {
            updateOverlayYtShortsActive(false)
        }
    }

    private fun resetFbOverlayTracking() {
        fbOverlayPresentSinceMs = null
        fbOverlayMissCount = 0
        fbOverlayFirstMissMs = 0L
        fbOverlayLastMissMs = 0L
        fbWorkerHandler?.removeCallbacks(fbOverlayShowRunnable)
        if (_overlayFbReelsActive.value) {
            updateOverlayFbReelsActive(false)
        }
    }

    private fun resetFbOverlayTrackingOnWorker() {
        fbOverlayPresentSinceMs = null
        fbOverlayMissCount = 0
        fbOverlayFirstMissMs = 0L
        fbOverlayLastMissMs = 0L
        fbWorkerHandler?.removeCallbacks(fbOverlayShowRunnable)
        if (_overlayFbReelsActive.value) {
            updateOverlayFbReelsActive(false)
        }
    }

    private fun updateInstaOverlayOnSnapshot(isMatched: Boolean, isScrollEvent: Boolean, now: Long) {
        if (isMatched) {
            instaOverlayMissCount = 0
            instaOverlayFirstMissMs = 0L
            instaOverlayLastMissMs = 0L
            if (_overlayInstaReelsActive.value) {
                instaOverlayPresentSinceMs = null
                return
            }
            val presentSince = instaOverlayPresentSinceMs
            if (presentSince == null) {
                instaOverlayPresentSinceMs = now
                scheduleInstaOverlayShowCheck()
            } else if (now - presentSince >= OVERLAY_SHOW_STABLE_MS) {
                instaOverlayPendingShowJob?.cancel()
                instaOverlayPendingShowJob = null
                instaOverlayPresentSinceMs = null
                updateOverlayInstaReelsActive(true)
                ensureLeaveWatchdog()
                logReelCount("overlay show (app=instagram, reason=reels_stable)")
            }
        } else {
            instaOverlayPresentSinceMs = null
            instaOverlayPendingShowJob?.cancel()
            instaOverlayPendingShowJob = null
            if (!_overlayInstaReelsActive.value) {
                instaOverlayMissCount = 0
                return
            }
            if (isScrollEvent) return
            if (instaOverlayMissCount == 0) {
                instaOverlayMissCount = 1
                instaOverlayFirstMissMs = now
                instaOverlayLastMissMs = now
            } else if (now - instaOverlayLastMissMs >= OVERLAY_MISS_MIN_GAP_MS) {
                instaOverlayMissCount++
                instaOverlayLastMissMs = now
            }
            if (instaOverlayMissCount >= OVERLAY_HIDE_MISS_THRESHOLD) {
                val elapsed = (now - instaOverlayFirstMissMs).coerceAtLeast(0L)
                resetInstaOverlayTracking()
                logReelCount("overlay hide (app=instagram, reason=left_reels, ms=$elapsed)")
            }
        }
    }

    private fun scheduleInstaOverlayShowCheck() {
        instaOverlayPendingShowJob?.cancel()
        instaOverlayPendingShowJob = serviceScope.launch {
            delay(OVERLAY_SHOW_STABLE_MS)
            val presentSince = instaOverlayPresentSinceMs ?: return@launch
            if (_overlayInstaReelsActive.value) return@launch
            if (!isSupportedSocialPackage(_currentApp.value) ||
                !_currentApp.value.contains("instagram", ignoreCase = true)
            ) {
                instaOverlayPresentSinceMs = null
                return@launch
            }
            if (System.currentTimeMillis() - presentSince < OVERLAY_SHOW_STABLE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return@launch
            try {
                if (liveRoot.packageName?.toString()?.contains("instagram", ignoreCase = true) != true) {
                    instaOverlayPresentSinceMs = null
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                if (inspectInstagramReelsLayout(liveRoot, w, h).isReelsLayout) {
                    instaOverlayPresentSinceMs = null
                    updateOverlayInstaReelsActive(true)
                    ensureLeaveWatchdog()
                    logReelCount("overlay show (app=instagram, reason=reels_stable)")
                } else {
                    instaOverlayPresentSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun updateYtOverlayOnSnapshot(isMatched: Boolean, isScrollEvent: Boolean, now: Long) {
        if (isMatched) {
            ytOverlayMissCount = 0
            ytOverlayFirstMissMs = 0L
            ytOverlayLastMissMs = 0L
            if (_overlayYtShortsActive.value) {
                ytOverlayPresentSinceMs = null
                return
            }
            val presentSince = ytOverlayPresentSinceMs
            if (presentSince == null) {
                ytOverlayPresentSinceMs = now
                scheduleYtOverlayShowCheck()
            } else if (now - presentSince >= OVERLAY_SHOW_STABLE_MS) {
                ytOverlayPendingShowJob?.cancel()
                ytOverlayPendingShowJob = null
                ytOverlayPresentSinceMs = null
                updateOverlayYtShortsActive(true)
                ensureLeaveWatchdog()
                logReelCount("overlay show (app=youtube, reason=reels_stable)")
            }
        } else {
            ytOverlayPresentSinceMs = null
            ytOverlayPendingShowJob?.cancel()
            ytOverlayPendingShowJob = null
            if (!_overlayYtShortsActive.value) {
                ytOverlayMissCount = 0
                return
            }
            if (isScrollEvent) return
            if (ytOverlayMissCount == 0) {
                ytOverlayMissCount = 1
                ytOverlayFirstMissMs = now
                ytOverlayLastMissMs = now
            } else if (now - ytOverlayLastMissMs >= OVERLAY_MISS_MIN_GAP_MS) {
                ytOverlayMissCount++
                ytOverlayLastMissMs = now
            }
            if (ytOverlayMissCount >= OVERLAY_HIDE_MISS_THRESHOLD) {
                val elapsed = (now - ytOverlayFirstMissMs).coerceAtLeast(0L)
                resetYtOverlayTracking()
                logReelCount("overlay hide (app=youtube, reason=left_reels, ms=$elapsed)")
            }
        }
    }

    private fun scheduleYtOverlayShowCheck() {
        ytOverlayPendingShowJob?.cancel()
        ytOverlayPendingShowJob = serviceScope.launch {
            delay(OVERLAY_SHOW_STABLE_MS)
            val presentSince = ytOverlayPresentSinceMs ?: return@launch
            if (_overlayYtShortsActive.value) return@launch
            if (!isSupportedSocialPackage(_currentApp.value) ||
                !_currentApp.value.contains("youtube", ignoreCase = true)
            ) {
                ytOverlayPresentSinceMs = null
                return@launch
            }
            if (System.currentTimeMillis() - presentSince < OVERLAY_SHOW_STABLE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return@launch
            try {
                if (liveRoot.packageName?.toString()?.contains("youtube", ignoreCase = true) != true) {
                    ytOverlayPresentSinceMs = null
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                if (inspectYouTubeShortsLayout(liveRoot, w, h).isShortsLayout) {
                    ytOverlayPresentSinceMs = null
                    updateOverlayYtShortsActive(true)
                    ensureLeaveWatchdog()
                    logReelCount("overlay show (app=youtube, reason=reels_stable)")
                } else {
                    ytOverlayPresentSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun onLeftSupportedApps(pkg: String, reason: String = "other_app", elapsedMs: Long = 0L) {
        // currentApp and overlay flags update first -> overlay hides on the very next frame
        updateCurrentApp(pkg)
        hideAllOverlays(reason = reason, elapsedMs = elapsedMs)
        resetReelsRuntimeState(preserveLastCountedIdentity = true)
        resetYtShortsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$pkg")
        updateYtShortsActive(false)
        scheduleResetFbReelsRuntimeState(preserveLastCountedIdentity = true, reason = "switched_to_$pkg")
    }

    private var leaveWatchdogJob: Job? = null

    /**
     * Overlay guard. Runs every 100ms ONLY while an overlay is visible (stops automatically once hidden
     * to save battery) and verifies rootInActiveWindow is still a supported app.
     *
     * 1. Foreground window is empty/null, Launcher, SystemUI, or non-supported app for 2 consecutive checks
     *    (~200ms debounce to avoid transition flicker) -> hide all overlays and clear flags immediately.
     * 2. Foreground app is supported -> verify Reels/Shorts fingerprint; 2 consecutive misses (~200ms) -> hide.
     */
    private fun ensureLeaveWatchdog() {
        if (leaveWatchdogJob?.isActive == true) return
        if (!hasAnyVisibleOverlay()) return
        leaveWatchdogJob = serviceScope.launch {
            var nonSupportedTicks = 0
            var nonSupportedFirstMissMs = 0L
            while (isActive) {
                delay(LEAVE_WATCHDOG_INTERVAL_MS)
                if (!hasAnyVisibleOverlay() || !isSupportedSocialPackage(_currentApp.value)) break

                val active = getActiveWindowPackageName()
                if (active.contains("inputmethod", ignoreCase = true)) {
                    // Keyboard open inside social app; keep overlay managed by Reels/Shorts detector
                    continue
                }

                if (active.isEmpty() || !isSupportedSocialPackage(active)) {
                    val now = System.currentTimeMillis()
                    if (nonSupportedTicks == 0) {
                        nonSupportedFirstMissMs = now
                    }
                    nonSupportedTicks++
                    if (nonSupportedTicks >= OVERLAY_HIDE_MISS_THRESHOLD) {
                        val elapsed = (now - nonSupportedFirstMissMs).coerceAtLeast(0L)
                        onLeftSupportedApps(active, reason = "watchdog", elapsedMs = elapsed)
                        break
                    }
                    continue
                }

                nonSupportedTicks = 0
                nonSupportedFirstMissMs = 0L

                if (FacebookReelsConfig.isSupportedFacebookPackage(active)) {
                    if (_overlayFbReelsActive.value) {
                        fbWorkerHandler?.post { guardFacebookOverlayOnWorker() }
                    }
                    continue
                }

                val now = System.currentTimeMillis()
                when {
                    active.contains("instagram", ignoreCase = true) -> {
                        if (_overlayInstaReelsActive.value) {
                            val matched = checkInstagramOverlayVisibleOrNull()
                            if (matched != null) {
                                updateInstaOverlayOnSnapshot(
                                    isMatched = matched,
                                    isScrollEvent = false,
                                    now = now
                                )
                            }
                        }
                    }
                    active.contains("youtube", ignoreCase = true) -> {
                        if (_overlayYtShortsActive.value) {
                            val matched = checkYouTubeOverlayVisibleOrNull()
                            if (matched != null) {
                                updateYtOverlayOnSnapshot(
                                    isMatched = matched,
                                    isScrollEvent = false,
                                    now = now
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** Package of the window the user is looking at; falls back to the interactive window list. */
    private fun getForegroundPackageName(): String {
        val fromRoot = getActiveWindowPackageName()
        if (fromRoot.isNotEmpty()) return fromRoot
        return try {
            val appWindow = windows?.firstOrNull {
                it.isActive && it.type == AccessibilityWindowInfo.TYPE_APPLICATION
            }
            val root = appWindow?.root
            try {
                root?.packageName?.toString() ?: ""
            } finally {
                safeRecycle(root)
            }
        } catch (_: Exception) {
            ""
        }
    }

    /** Returns null when root cannot be read (so a transient hiccup never counts as a miss). */
    private fun checkInstagramOverlayVisibleOrNull(): Boolean? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return null
        return try {
            val rootPkg = try { root.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (rootPkg.isNotEmpty() && !rootPkg.contains("instagram", ignoreCase = true)) {
                return null
            }
            val (w, h) = getScreenDimensions()
            inspectInstagramReelsLayout(root, w, h).isReelsLayout
        } catch (_: Exception) {
            null
        } finally {
            safeRecycle(root)
        }
    }

    /** Returns null when root cannot be read (so a transient hiccup never counts as a miss). */
    private fun checkYouTubeOverlayVisibleOrNull(): Boolean? {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return null
        return try {
            val rootPkg = try { root.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (rootPkg.isNotEmpty() && !rootPkg.contains("youtube", ignoreCase = true)) {
                return null
            }
            val (w, h) = getScreenDimensions()
            inspectYouTubeShortsLayout(root, w, h).isShortsLayout
        } catch (_: Exception) {
            null
        } finally {
            safeRecycle(root)
        }
    }

    private fun getActiveWindowPackageName(): String {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return ""
        return try {
            root.packageName?.toString() ?: ""
        } catch (_: Exception) {
            ""
        } finally {
            safeRecycle(root)
        }
    }

    private fun handleYouTubeAccessibilityEvent(event: AccessibilityEvent) {
        val now = System.currentTimeMillis()
        val eventType = event.eventType
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isWindowStateChanged = eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        // Throttle rapid content-changed bursts to 100ms; never drop scroll hints or window transitions
        if (!isScrollEvent && !isWindowStateChanged &&
            now - lastYtTreeScanTimeMs < YouTubeShortsConfig.TREE_SCAN_MIN_INTERVAL_MS
        ) {
            return
        }
        lastYtTreeScanTimeMs = now

        val root = obtainActiveRoot(event)
        if (root == null) {
            if (isScrollEvent) {
                // BUG 2: Scroll with null root is only a transition hint, never drops state to INACTIVE
                handleYouTubeScrollHint(event, null, now)
            } else {
                updateYtOverlayOnSnapshot(isMatched = false, isScrollEvent = false, now = now)
                // BUG 4: Only start 1000ms missing timer; do not reset state or cancel pending polling
                handleYtLayoutMissing(now, "null rootInActiveWindow")
            }
            return
        }

        try {
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = inspectYouTubeShortsLayout(root, screenW, screenH)

            if (isScrollEvent) {
                handleYouTubeScrollHint(event, snapshot, now)
            }

            maybeTriggerYouTubeTreeDump(root, snapshot)

            // Separate overlay visibility tracker (300ms stable show, 2 consecutive misses ~200ms hide)
            if (isWindowStateChanged && !snapshot.isShortsLayout && _overlayYtShortsActive.value) {
                resetYtOverlayTracking()
                logReelCount("overlay hide (app=youtube, reason=left_reels, ms=0)")
            } else {
                updateYtOverlayOnSnapshot(
                    isMatched = snapshot.isShortsLayout,
                    isScrollEvent = isScrollEvent,
                    now = now
                )
            }

            // BUG 2 & BUG 4: On scroll events while ACTIVE, never treat a mid-swipe frame as layout exit
            if (isScrollEvent && ytShortsState == ReelsState.ACTIVE && !snapshot.isShortsLayout) {
                return
            }

            processYtShortsStateMachine(snapshot, now)
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error processing YouTube accessibility tree", e)
        } finally {
            safeRecycle(root)
        }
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
     * BUG 1 & BUG 2:
     * Scroll event is a swipe transition hint only (never resets state to INACTIVE).
     * Cancels any previous pending timer and starts a fresh 100ms Handler polling cycle.
     */
    private fun handleYouTubeScrollHint(
        event: AccessibilityEvent,
        snapshot: YtShortsLayoutSnapshot?,
        now: Long
    ) {
        val source = try { event.source } catch (_: Exception) { null }
        val sourceViewId = try { source?.viewIdResourceName ?: "" } catch (_: Exception) { "" }
        safeRecycle(source)

        if (ytShortsState != ReelsState.ACTIVE) return
        if (snapshot?.hasVisibleEditText == true) return

        // Swipe transition = new reel signal, NOT exit -> cancel any pending INACTIVE countdown
        lastYtScrollHintTimeMs = now
        ytMissingSinceMs = null
        ytPendingInactiveJob?.cancel()
        ytPendingInactiveJob = null
        updateLastScrollTime()

        // Cancel old pending timer and start fresh 100ms polling cycle for the new swipe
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
            // Either reel_recycler or right-side fingerprint is present -> cancel any pending INACTIVE transition
            ytMissingSinceMs = null
            ytPendingInactiveJob?.cancel()
            ytPendingInactiveJob = null

            when (ytShortsState) {
                ReelsState.INACTIVE -> {
                    val presentSince = ytPresentSinceMs
                    if (presentSince == null) {
                        ytPresentSinceMs = now
                        scheduleYtActiveTransitionCheck()
                    } else if (now - presentSince >= YouTubeShortsConfig.ACTIVE_DEBOUNCE_MS) {
                        ytPendingActiveJob?.cancel()
                        ytPendingActiveJob = null
                        transitionYtToActive(snapshot, now)
                    }
                }
                ReelsState.ACTIVE -> {
                    onYtActiveSnapshotObserved(snapshot, now)
                }
            }
        } else {
            // BUG 2 & BUG 4: Transition frame with missing right column / empty identity must NOT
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
        ytPendingActiveJob?.cancel()
        ytPendingActiveJob = null

        if (ytShortsState == ReelsState.ACTIVE) {
            // BUG 2 & BUG 4: Keep state ACTIVE and keep pending poll running during transition frames.
            // Only transition INACTIVE after 1000ms of continuous absence.
            val missingSince = ytMissingSinceMs
            if (missingSince == null) {
                ytMissingSinceMs = now
                scheduleYtInactiveTransitionCheck(reason)
            } else if (now - missingSince >= YouTubeShortsConfig.INACTIVE_DEBOUNCE_MS) {
                ytPendingInactiveJob?.cancel()
                ytPendingInactiveJob = null
                transitionYtToInactive(reason)
            }
        }
    }

    private fun scheduleYtActiveTransitionCheck() {
        ytPendingActiveJob?.cancel()
        ytPendingActiveJob = serviceScope.launch {
            delay(YouTubeShortsConfig.ACTIVE_DEBOUNCE_MS)
            val presentSince = ytPresentSinceMs ?: return@launch
            if (ytShortsState != ReelsState.INACTIVE) return@launch
            if (System.currentTimeMillis() - presentSince < YouTubeShortsConfig.ACTIVE_DEBOUNCE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return@launch
            try {
                if (liveRoot.packageName?.toString()?.contains("youtube", ignoreCase = true) != true) {
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                val liveSnapshot = inspectYouTubeShortsLayout(liveRoot, w, h)
                if (liveSnapshot.isShortsLayout) {
                    transitionYtToActive(liveSnapshot, System.currentTimeMillis())
                } else {
                    ytPresentSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun scheduleYtInactiveTransitionCheck(reason: String) {
        ytPendingInactiveJob?.cancel()
        ytPendingInactiveJob = serviceScope.launch {
            delay(YouTubeShortsConfig.INACTIVE_DEBOUNCE_MS)
            val missingSince = ytMissingSinceMs ?: return@launch
            if (ytShortsState != ReelsState.ACTIVE) return@launch
            val now = System.currentTimeMillis()
            if (now - missingSince < YouTubeShortsConfig.INACTIVE_DEBOUNCE_MS) return@launch

            val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
            try {
                if (liveRoot == null ||
                    liveRoot.packageName?.toString()?.contains("youtube", ignoreCase = true) != true
                ) {
                    transitionYtToInactive(reason)
                    return@launch
                }
                val (w, h) = getScreenDimensions()
                val liveSnapshot = inspectYouTubeShortsLayout(liveRoot, w, h)
                // Only go INACTIVE when BOTH reel_recycler AND right-column fingerprint are missing (or EditText visible)
                if (!liveSnapshot.isShortsLayout &&
                    ((!liveSnapshot.hasReelRecycler && !liveSnapshot.rightColumn.matched) || liveSnapshot.hasVisibleEditText)
                ) {
                    transitionYtToInactive(liveSnapshot.debugReason)
                } else {
                    ytMissingSinceMs = null
                }
            } finally {
                safeRecycle(liveRoot)
            }
        }
    }

    private fun transitionYtToActive(snapshot: YtShortsLayoutSnapshot, now: Long) {
        ytShortsState = ReelsState.ACTIVE
        ytPresentSinceMs = null
        ytMissingSinceMs = null
        updateYtShortsActive(true)
        updateLastScrollTime()

        // BUG 1: Start 100ms Handler polling immediately on INACTIVE -> ACTIVE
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
        stopYtPendingCycle()
        updateYtShortsActive(false)
        if (_overlayYtShortsActive.value) {
            resetYtOverlayTracking()
            logReelCount("overlay hide (app=youtube, reason=left_reels, ms=0)")
        }
        logReelCount(
            "yt state ACTIVE -> INACTIVE ($reason | recentIdentitiesPreserved=${ytRecentCountedIdentities.size})"
        )
    }

    /**
     * Called on accessibility events while Shorts is ACTIVE.
     * - If a late caption arrives for the currently counted handle, updates key silently (BUG 3).
     * - If a brand-new handle appears while not pending (e.g. swipe without scroll event),
     *   starts the 100ms Handler polling cycle so it resolves even if events stop (BUG 1).
     */
    private fun onYtActiveSnapshotObserved(snapshot: YtShortsLayoutSnapshot, now: Long) {
        val currentIdentity = snapshot.identity
        if (currentIdentity.isEmpty) return

        // BUG 3: If caption arrived later for the same handle, update stored key without counting
        if (tryRefineLateCaptionForSameHandle(currentIdentity, now, waitMs = currentYtPendingWaitMs(now))) {
            return
        }

        // If polling is already active, let the 100ms Handler loop resolve it deterministically
        if (ytPendingCount) return

        // If a new identity appeared without a prior scroll event, start 100ms polling now
        if (!isDuplicateInRecentYtIdentities(currentIdentity)) {
            startYtPendingCycle("identity_change", now, seedIdentity = currentIdentity)
        }
    }

    // =========================================================================
    // BUG 1: 100ms HANDLER POLLING LOOP FOR PENDING YOUTUBE SHORTS
    // =========================================================================

    private fun startYtPendingCycle(
        reason: String,
        now: Long,
        seedIdentity: YtShortIdentity? = null
    ) {
        ytPollHandler.removeCallbacks(ytPendingPollRunnable)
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
        ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
    }

    private fun stopYtPendingCycle() {
        ytPollHandler.removeCallbacks(ytPendingPollRunnable)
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
     * Polls rootInActiveWindow every 100ms while pendingCount == true, independent of accessibility events.
     * - Keeps polling on transition frames (empty identity / transient right-column failure) without changing state (BUG 4).
     * - Requires non-empty identity to remain continuously same for 300ms (stableMs >= 300) before counting.
     * - Times out cleanly at 2000ms with "yt skipped: identity timeout" if identity stays empty.
     */
    private fun pollYtPendingIdentity() {
        if (!ytPendingCount || ytShortsState != ReelsState.ACTIVE) {
            stopYtPendingCycle()
            return
        }

        val now = System.currentTimeMillis()
        val waitMs = currentYtPendingWaitMs(now)

        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        if (liveRoot == null) {
            if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount(
                    "yt skipped: identity timeout (null root) | handle=none | caption=dropped | topFrac=n/a (stableMs=0, waitMs=$waitMs)"
                )
                stopYtPendingCycle()
            } else {
                ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
            }
            return
        }

        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (!rootPkg.contains("youtube", ignoreCase = true)) {
                if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                    logReelCount(
                        "yt skipped: identity timeout (pkg=$rootPkg) | handle=none | caption=dropped | topFrac=n/a (stableMs=0, waitMs=$waitMs)"
                    )
                    stopYtPendingCycle()
                } else {
                    ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
                }
                return
            }

            val (w, h) = getScreenDimensions()
            val snapshot = YouTubeShortsDetector.evaluate(liveRoot, w, h)

            // If layout matched on this poll, clear any transient missing timer (BUG 4)
            if (snapshot.isShortsLayout) {
                ytMissingSinceMs = null
                ytPendingInactiveJob?.cancel()
                ytPendingInactiveJob = null
            }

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
                } else {
                    ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
                }
                return
            }

            // Case 2: Late caption arrived for the same handle -> refine stored key, do NOT count as new reel (BUG 3)
            if (tryRefineLateCaptionForSameHandle(identity, now, waitMs = waitMs)) {
                return
            }

            // Case 3: Identity is already in last 3 counted identities
            if (isDuplicateInRecentYtIdentities(identity)) {
                ytStableIdentity = null
                ytStableSinceMs = 0L
                val waitingForNewSwipeReel = ytPendingReason.startsWith("scroll_hint")
                if (waitingForNewSwipeReel && waitMs < YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                    // Old Short is still sliding out after swipe -> keep polling until new Short settles
                    ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
                } else {
                    logReelCount(
                        "yt skipped: duplicate in last ${YouTubeShortsConfig.RECENT_IDENTITY_HISTORY_SIZE} identities | handle=${identity.channel} | caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | topFrac=${identity.formatTopFrac()} (stableMs=0, waitMs=$waitMs)"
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
                    ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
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
            } else {
                ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error in YouTube Shorts 100ms poll", e)
            if (waitMs >= YouTubeShortsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount("yt skipped: identity timeout (poll error) (stableMs=0, waitMs=$waitMs)")
                stopYtPendingCycle()
            } else {
                ytPollHandler.postDelayed(ytPendingPollRunnable, YouTubeShortsConfig.POLL_INTERVAL_MS)
            }
        } finally {
            safeRecycle(liveRoot)
        }
    }

    /**
     * BUG 3: If caption arrives late (or updates) while handle is unchanged from the last counted reel,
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

    private fun isDuplicateInRecentYtIdentities(candidate: YtShortIdentity): Boolean {
        val candidateKey = candidate.normalizedKey()
        return ytRecentCountedIdentities.any { existing ->
            existing.normalizedKey() == candidateKey ||
                (existing.channel == candidate.channel && (candidate.titlePart.isEmpty() || existing.titlePart.isEmpty()))
        }
    }

    private fun recordYtCountedIdentity(identity: YtShortIdentity) {
        lastCountedYtShortIdentity = identity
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
        ytPendingActiveJob?.cancel()
        ytPendingActiveJob = null
        ytPendingInactiveJob?.cancel()
        ytPendingInactiveJob = null
        stopYtPendingCycle()
        ytPresentSinceMs = null
        ytMissingSinceMs = null
        lastYtScrollHintTimeMs = 0L
        if (ytShortsState != ReelsState.INACTIVE) {
            ytShortsState = ReelsState.INACTIVE
            updateYtShortsActive(false)
            // BUG 2: Never drop ACTIVE -> INACTIVE silently; always log the reason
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
    // FACEBOOK REELS — GEOMETRY STATE MACHINE, FREEZE & 100ms BACKGROUND POLL
    // (com.facebook.katana & com.facebook.lite ONLY; isolated on HandlerThread)
    // =========================================================================

    private fun getOrStartFbWorkerHandler(): Handler? {
        if (isServiceDestroyed) return null
        synchronized(fbWorkerLock) {
            if (isServiceDestroyed) return null
            val existing = fbWorkerHandler
            val thread = fbWorkerThread
            if (existing != null && thread != null && thread.isAlive) {
                return existing
            }
            val newThread = HandlerThread("FbReelsWorker", Process.THREAD_PRIORITY_BACKGROUND)
            newThread.start()
            val newHandler = Handler(newThread.looper)
            fbWorkerThread = newThread
            fbWorkerHandler = newHandler
            return newHandler
        }
    }

    private fun shutdownFbWorker() {
        synchronized(fbWorkerLock) {
            val handler = fbWorkerHandler
            handler?.removeCallbacksAndMessages(null)
            fbPendingEventEvalRunnable = null
            fbWorkerHandler = null
            fbWorkerThread?.quitSafely()
            fbWorkerThread = null
        }
        fbInForeground = false
        fbReelsState = ReelsState.INACTIVE
        updateFbReelsActive(false)
        resetFbOverlayTrackingOnWorker()
    }

    private fun handleFacebookAccessibilityEvent(event: AccessibilityEvent, packageName: String) {
        val now = System.currentTimeMillis()
        val eventType = event.eventType
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        val isHighPriority = isScrollEvent || eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        // Requirement 6: 100ms throttle on non-scroll/non-window-state content bursts
        if (!isHighPriority && now - lastFbTreeScanTimeMs < FacebookReelsConfig.TREE_SCAN_MIN_INTERVAL_MS) {
            return
        }
        lastFbTreeScanTimeMs = now

        val sourceLabel = if (isScrollEvent) {
            val src = try { event.source } catch (_: Exception) { null }
            try {
                val srcId = try { src?.viewIdResourceName } catch (_: Exception) { null }
                val srcCls = try { src?.className?.toString() } catch (_: Exception) { null }
                srcId?.substringAfterLast("/") ?: srcCls?.substringAfterLast(".") ?: "unknown"
            } finally {
                safeRecycle(src)
            }
        } else {
            ""
        }

        val worker = getOrStartFbWorkerHandler() ?: return
        if (isScrollEvent) {
            worker.post {
                processFbEventOnWorker(
                    eventType = eventType,
                    sourceLabel = sourceLabel,
                    packageName = packageName,
                    eventTimeMs = now
                )
            }
        } else {
            // Coalesce bursty content events so background worker stays responsive
            fbPendingEventEvalRunnable?.let { worker.removeCallbacks(it) }
            val task = Runnable {
                processFbEventOnWorker(
                    eventType = eventType,
                    sourceLabel = sourceLabel,
                    packageName = packageName,
                    eventTimeMs = System.currentTimeMillis()
                )
            }
            fbPendingEventEvalRunnable = task
            worker.post(task)
        }
    }

    private fun processFbEventOnWorker(
        eventType: Int,
        sourceLabel: String,
        packageName: String,
        eventTimeMs: Long
    ) {
        if (!fbInForeground || isServiceDestroyed) return

        val now = System.currentTimeMillis()
        val isScrollEvent = eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        fbActivePackageName = packageName

        // Requirement 3: Scroll events are ONLY a "check again soon" hint, never the counting trigger
        // and never reset state to INACTIVE. Ignored while frozen (comments/share sheet open).
        if (isScrollEvent && fbReelsState == ReelsState.ACTIVE) {
            if (fbIsFrozen) {
                logReelCount("fb scroll ignored: state FROZEN (comments/share sheet open)")
            } else {
                fbMissingSinceMs = null
                fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
                updateLastScrollTime()
                startFbPendingCycleOnWorker(
                    reason = "scroll_hint(src=$sourceLabel)",
                    now = now,
                    seedIdentity = null
                )
                logReelCount("fb scroll hint: src=$sourceLabel -> pendingCount=true (100ms poll)")
                checkFbDailyLimitIfNeeded(packageName)
            }
        }

        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        if (liveRoot == null) {
            if (!isScrollEvent) {
                updateFbOverlayOnSnapshotOnWorker(
                    isMatched = false,
                    isSheetFrozen = false,
                    isScrollEvent = false,
                    now = now
                )
                if (fbReelsState == ReelsState.ACTIVE && !fbIsFrozen) {
                    scheduleFbInactiveIfMissingOnWorker(now, "null rootInActiveWindow")
                }
            }
            return
        }

        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            val effectivePkg = if (FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) {
                rootPkg
            } else if (rootPkg.isEmpty()) {
                packageName
            } else {
                // Non-Facebook root window (e.g. transient system overlay); do not misclassify as missing Reels
                return
            }

            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(liveRoot, screenW, screenH, effectivePkg)

            // Optional continuous TreeDump when toggle is ON
            maybeTriggerFacebookTreeDump(liveRoot, snapshot)

            // Separate overlay visibility tracker (300ms stable show, 2 consecutive misses ~200ms hide)
            val isFbOverlayMatched = !snapshot.isSheetFrozen &&
                    snapshot.isReelsLayout &&
                    snapshot.excludedScreenReason.isEmpty()
            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                !snapshot.isSheetFrozen &&
                !isFbOverlayMatched &&
                _overlayFbReelsActive.value
            ) {
                resetFbOverlayTrackingOnWorker()
                logReelCount("overlay hide (app=facebook, reason=left_reels, ms=0)")
            } else {
                updateFbOverlayOnSnapshotOnWorker(
                    isMatched = isFbOverlayMatched,
                    isSheetFrozen = snapshot.isSheetFrozen,
                    isScrollEvent = isScrollEvent,
                    now = now
                )
            }

            // Requirement 2: FREEZE state when comments panel, share sheet, or bottom sheet is open
            if (snapshot.isSheetFrozen) {
                if (fbReelsState == ReelsState.ACTIVE) {
                    enterFbFrozenStateOnWorker(snapshot.freezeReason)
                } else {
                    fbPresentSinceMs = null
                    fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)
                }
                return
            } else if (fbIsFrozen) {
                fbIsFrozen = false
                logReelCount("fb state UNFROZEN -> ACTIVE (sheet closed)")
            }

            if (snapshot.isReelsLayout) {
                fbMissingSinceMs = null
                fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)

                if (fbReelsState == ReelsState.INACTIVE) {
                    if (fbPresentSinceMs == null) {
                        fbPresentSinceMs = now
                        fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)
                        fbWorkerHandler?.postDelayed(fbActiveCheckRunnable, FacebookReelsConfig.ACTIVE_DEBOUNCE_MS)
                    } else if (now - fbPresentSinceMs!! >= FacebookReelsConfig.ACTIVE_DEBOUNCE_MS) {
                        fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)
                        transitionFbToActiveOnWorker(snapshot, now)
                    }
                } else {
                    // Already ACTIVE
                    if (snapshot.isAd) {
                        if (fbPendingCount) {
                            val waitMs = now - fbPendingStartedAtMs
                            logReelCount("fb skipped: ad reel (exact match='${snapshot.adMatchedLabel}') | author=${snapshot.identity.author.ifEmpty { "none" }} | waitMs=$waitMs")
                            stopFbPendingCycleOnWorker()
                        }
                        return
                    }

                    val identity = snapshot.identity
                    if (snapshot.hasFullScreenContainer &&
                        snapshot.rightColumn.hasCoreActionRoles &&
                        identity.hasValidAuthor &&
                        !fbPendingCount
                    ) {
                        if (tryRefineLateFbCaptionOnWorker(identity, now)) {
                            logReelCount("fb skipped: late caption within 1s (key updated='${identity.normalizedKey()}')")
                        } else if (!isInRecentFbIdentitiesOnWorker(identity)) {
                            startFbPendingCycleOnWorker(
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
                fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)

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
                    scheduleFbInactiveIfMissingOnWorker(now, snapshot.debugReason)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error processing Facebook Reels accessibility tree", e)
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun updateFbOverlayOnSnapshotOnWorker(
        isMatched: Boolean,
        isSheetFrozen: Boolean,
        isScrollEvent: Boolean,
        now: Long
    ) {
        if (isSheetFrozen) {
            fbOverlayMissCount = 0
            fbOverlayFirstMissMs = 0L
            fbOverlayLastMissMs = 0L
            return
        }
        if (isMatched) {
            fbOverlayMissCount = 0
            fbOverlayFirstMissMs = 0L
            fbOverlayLastMissMs = 0L
            if (_overlayFbReelsActive.value) {
                fbOverlayPresentSinceMs = null
                return
            }
            val presentSince = fbOverlayPresentSinceMs
            if (presentSince == null) {
                fbOverlayPresentSinceMs = now
                fbWorkerHandler?.removeCallbacks(fbOverlayShowRunnable)
                fbWorkerHandler?.postDelayed(fbOverlayShowRunnable, OVERLAY_SHOW_STABLE_MS)
            } else if (now - presentSince >= OVERLAY_SHOW_STABLE_MS) {
                fbWorkerHandler?.removeCallbacks(fbOverlayShowRunnable)
                fbOverlayPresentSinceMs = null
                updateOverlayFbReelsActive(true)
                serviceScope.launch { ensureLeaveWatchdog() }
                logReelCount("overlay show (app=facebook, reason=reels_stable)")
            }
        } else {
            fbOverlayPresentSinceMs = null
            fbWorkerHandler?.removeCallbacks(fbOverlayShowRunnable)
            if (!_overlayFbReelsActive.value) {
                fbOverlayMissCount = 0
                return
            }
            if (isScrollEvent) return
            if (fbOverlayMissCount == 0) {
                fbOverlayMissCount = 1
                fbOverlayFirstMissMs = now
                fbOverlayLastMissMs = now
            } else if (now - fbOverlayLastMissMs >= OVERLAY_MISS_MIN_GAP_MS) {
                fbOverlayMissCount++
                fbOverlayLastMissMs = now
            }
            if (fbOverlayMissCount >= OVERLAY_HIDE_MISS_THRESHOLD) {
                val elapsed = (now - fbOverlayFirstMissMs).coerceAtLeast(0L)
                resetFbOverlayTrackingOnWorker()
                logReelCount("overlay hide (app=facebook, reason=left_reels, ms=$elapsed)")
            }
        }
    }

    private fun verifyFbOverlayShowOnWorker() {
        if (!fbInForeground || isServiceDestroyed || _overlayFbReelsActive.value) return
        val presentSince = fbOverlayPresentSinceMs ?: return
        val now = System.currentTimeMillis()
        if (now - presentSince < OVERLAY_SHOW_STABLE_MS) {
            val remaining = OVERLAY_SHOW_STABLE_MS - (now - presentSince)
            fbWorkerHandler?.postDelayed(fbOverlayShowRunnable, remaining.coerceAtLeast(25L))
            return
        }
        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            val effectivePkg = if (FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) {
                rootPkg
            } else {
                fbActivePackageName
            }
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(liveRoot, screenW, screenH, effectivePkg)
            if (!snapshot.isSheetFrozen && snapshot.isReelsLayout && snapshot.excludedScreenReason.isEmpty()) {
                fbOverlayPresentSinceMs = null
                updateOverlayFbReelsActive(true)
                serviceScope.launch { ensureLeaveWatchdog() }
                logReelCount("overlay show (app=facebook, reason=reels_stable)")
            } else {
                fbOverlayPresentSinceMs = null
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error verifying Facebook overlay show stability", e)
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun guardFacebookOverlayOnWorker() {
        if (!fbInForeground || isServiceDestroyed) {
            resetFbOverlayTrackingOnWorker()
            return
        }
        if (!_overlayFbReelsActive.value && fbOverlayPresentSinceMs == null) return
        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (rootPkg.isNotEmpty() && !FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) {
                return
            }
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(
                liveRoot, screenW, screenH, rootPkg.ifEmpty { fbActivePackageName }
            )
            updateFbOverlayOnSnapshotOnWorker(
                isMatched = !snapshot.isSheetFrozen &&
                        snapshot.isReelsLayout &&
                        snapshot.excludedScreenReason.isEmpty(),
                isSheetFrozen = snapshot.isSheetFrozen,
                isScrollEvent = false,
                now = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error in Facebook overlay guard", e)
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun verifyFbActiveDebounceOnWorker() {
        if (!fbInForeground || isServiceDestroyed || fbReelsState == ReelsState.ACTIVE) return
        val presentSince = fbPresentSinceMs ?: return
        val now = System.currentTimeMillis()
        if (now - presentSince < FacebookReelsConfig.ACTIVE_DEBOUNCE_MS) {
            val remaining = FacebookReelsConfig.ACTIVE_DEBOUNCE_MS - (now - presentSince)
            fbWorkerHandler?.postDelayed(fbActiveCheckRunnable, remaining.coerceAtLeast(25L))
            return
        }

        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            val effectivePkg = if (FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) rootPkg else fbActivePackageName
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(liveRoot, screenW, screenH, effectivePkg)
            if (!snapshot.isSheetFrozen && snapshot.isReelsLayout) {
                transitionFbToActiveOnWorker(snapshot, now)
            } else {
                fbPresentSinceMs = null
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error verifying Facebook Reels ACTIVE debounce", e)
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun transitionFbToActiveOnWorker(snapshot: FbReelsLayoutSnapshot, now: Long) {
        if (fbReelsState == ReelsState.ACTIVE) return
        fbReelsState = ReelsState.ACTIVE
        fbIsFrozen = false
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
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
        startFbPendingCycleOnWorker(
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

    private fun scheduleFbInactiveIfMissingOnWorker(now: Long, reason: String) {
        if (fbReelsState != ReelsState.ACTIVE || fbIsFrozen) return
        if (fbMissingSinceMs == null) {
            // FIX 4: Never change state on a single-frame "too few candidates" flicker.
            // Re-verify every 250ms and only transition to INACTIVE if continuously missing >= 1000ms.
            fbMissingSinceMs = now
            fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
            fbWorkerHandler?.postDelayed(fbInactiveCheckRunnable, 250L)
        } else if (now - fbMissingSinceMs!! >= FacebookReelsConfig.INACTIVE_DEBOUNCE_MS) {
            fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
            transitionFbToInactiveOnWorker("missing >= 1000ms ($reason)")
        }
    }

    private fun verifyFbInactiveDebounceOnWorker() {
        if (!fbInForeground || isServiceDestroyed || fbReelsState != ReelsState.ACTIVE || fbIsFrozen) return
        val missingSince = fbMissingSinceMs ?: return
        val now = System.currentTimeMillis()
        val elapsedMissingMs = now - missingSince

        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        if (liveRoot == null) {
            if (elapsedMissingMs >= FacebookReelsConfig.INACTIVE_DEBOUNCE_MS) {
                transitionFbToInactiveOnWorker("missing >= 1000ms (null rootInActiveWindow)")
            } else {
                val nextDelay = (FacebookReelsConfig.INACTIVE_DEBOUNCE_MS - elapsedMissingMs).coerceIn(50L, 250L)
                fbWorkerHandler?.postDelayed(fbInactiveCheckRunnable, nextDelay)
            }
            return
        }

        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (rootPkg.isNotEmpty() && !FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) {
                transitionFbToInactiveOnWorker("left Facebook (activeWindow=$rootPkg)")
                return
            }
            val effectivePkg = rootPkg.ifEmpty { fbActivePackageName }
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(liveRoot, screenW, screenH, effectivePkg)

            if (snapshot.isSheetFrozen) {
                // Sheet opened — FREEZE instead of exiting to INACTIVE!
                enterFbFrozenStateOnWorker(snapshot.freezeReason)
                return
            }
            if (snapshot.isReelsLayout || snapshot.hasConfiguredReelId) {
                // Recovered from single-frame flicker -> stay ACTIVE
                fbMissingSinceMs = null
                return
            }
            if (elapsedMissingMs >= FacebookReelsConfig.INACTIVE_DEBOUNCE_MS) {
                transitionFbToInactiveOnWorker("missing >= 1000ms (${snapshot.debugReason})")
            } else {
                val nextDelay = (FacebookReelsConfig.INACTIVE_DEBOUNCE_MS - elapsedMissingMs).coerceIn(50L, 250L)
                fbWorkerHandler?.postDelayed(fbInactiveCheckRunnable, nextDelay)
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error verifying Facebook Reels INACTIVE debounce", e)
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun transitionFbToInactiveOnWorker(reason: String) {
        val wasActive = fbReelsState == ReelsState.ACTIVE
        fbReelsState = ReelsState.INACTIVE
        fbIsFrozen = false
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)
        fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
        stopFbPendingCycleOnWorker()
        updateFbReelsActive(false)
        if (_overlayFbReelsActive.value) {
            resetFbOverlayTrackingOnWorker()
            logReelCount("overlay hide (app=facebook, reason=left_reels, ms=0)")
        }
        if (wasActive) {
            logReelCount("fb state ACTIVE -> INACTIVE ($reason)")
        }
    }

    private fun enterFbFrozenStateOnWorker(freezeReason: String) {
        fbMissingSinceMs = null
        fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
        val wasPending = fbPendingCount
        val waitMs = if (wasPending) System.currentTimeMillis() - fbPendingStartedAtMs else 0L
        stopFbPendingCycleOnWorker()
        if (!fbIsFrozen) {
            fbIsFrozen = true
            val pendingNote = if (wasPending) " | pending cancelled (waitMs=$waitMs)" else ""
            logReelCount("fb state FROZEN ($freezeReason)$pendingNote")
        }
    }

    private fun startFbPendingCycleOnWorker(
        reason: String,
        now: Long,
        seedIdentity: FbReelIdentity?
    ) {
        // Cancel any previous pending poll and start a fresh 100ms polling cycle
        fbWorkerHandler?.removeCallbacks(fbPendingPollRunnable)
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
        fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
    }

    private fun stopFbPendingCycleOnWorker() {
        fbWorkerHandler?.removeCallbacks(fbPendingPollRunnable)
        fbPendingCount = false
        fbPendingStartedAtMs = 0L
        fbPendingReason = ""
        fbStableIdentity = null
        fbStableSinceMs = 0L
    }

    private fun pollFbPendingIdentityOnWorker() {
        if (!fbPendingCount || !fbInForeground || isServiceDestroyed || fbReelsState != ReelsState.ACTIVE || fbIsFrozen) {
            stopFbPendingCycleOnWorker()
            return
        }

        val now = System.currentTimeMillis()
        val waitMs = now - fbPendingStartedAtMs

        val liveRoot = try { rootInActiveWindow } catch (_: Exception) { null }
        if (liveRoot == null) {
            if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                logReelCount("fb skipped: identity timeout (null root) (stableMs=0, waitMs=$waitMs)")
                stopFbPendingCycleOnWorker()
            } else {
                fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
            }
            return
        }

        try {
            val rootPkg = try { liveRoot.packageName?.toString() ?: "" } catch (_: Exception) { "" }
            if (rootPkg.isNotEmpty() && !FacebookReelsConfig.isSupportedFacebookPackage(rootPkg)) {
                if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                    logReelCount("fb skipped: identity timeout (non-Facebook root=$rootPkg) (stableMs=0, waitMs=$waitMs)")
                    stopFbPendingCycleOnWorker()
                } else {
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                }
                return
            }

            val effectivePkg = rootPkg.ifEmpty { fbActivePackageName }
            val (screenW, screenH) = getScreenDimensions()
            val snapshot = FacebookReelsDetector.evaluate(liveRoot, screenW, screenH, effectivePkg)

            if (snapshot.isSheetFrozen) {
                enterFbFrozenStateOnWorker(snapshot.freezeReason)
                return
            }

            // FIX 3: Never count on Notifications, Search, or Profile screens
            if (snapshot.excludedScreenReason.isNotEmpty()) {
                logReelCount("fb skipped: excluded screen (${snapshot.excludedScreenReason}) (stableMs=0, waitMs=$waitMs)")
                stopFbPendingCycleOnWorker()
                return
            }

            if (snapshot.isReelsLayout) {
                fbMissingSinceMs = null
                fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
            }

            // Requirement 5: Skip ads on exact match ("Sponsored" or "Ad" ONLY)
            if (snapshot.isAd) {
                logReelCount(
                    "fb skipped: ad reel (exact match='${snapshot.adMatchedLabel}') | " +
                        "author=${snapshot.identity.author.ifEmpty { "none" }} | waitMs=$waitMs"
                )
                stopFbPendingCycleOnWorker()
                return
            }

            // FIX 3 & FIX 4: Require isReelsLayout=true, hasFullScreen=true, and >= 3 core right-column roles
            // (Like + Comment + Share). Tolerate single-frame flickers until 2000ms timeout.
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
                    stopFbPendingCycleOnWorker()
                } else {
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                }
                return
            }

            // FIX 1: Require valid author parsed strictly from patterns a > b > c > d
            val identity = snapshot.identity
            if (!identity.hasValidAuthor) {
                fbStableIdentity = null
                fbStableSinceMs = 0L
                if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                    logReelCount(
                        "fb skipped: no valid author | authorPattern=none | caption=${identity.captionStatusLabel()} | " +
                            "coreRoles=${snapshot.rightColumn.coreActionRoleCount}/3 (stableMs=0, waitMs=$waitMs)"
                    )
                    stopFbPendingCycleOnWorker()
                } else {
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                }
                return
            }

            // FIX 2: Late caption arrival within 1s with same author updates key without counting
            if (tryRefineLateFbCaptionOnWorker(identity, now)) {
                logReelCount(
                    "fb skipped: late caption for same author within 1s (key updated='${identity.normalizedKey()}') | " +
                        "authorPattern=${identity.authorPattern} | waitMs=$waitMs"
                )
                stopFbPendingCycleOnWorker()
                return
            }

            // Duplicate protection against last 3 counted identities
            if (isInRecentFbIdentitiesOnWorker(identity)) {
                if (fbPendingReason.startsWith("scroll_hint") && waitMs < FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                    // Old reel still settling out after swipe hint; keep polling for new reel
                    fbStableIdentity = null
                    fbStableSinceMs = 0L
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                    return
                }
                logReelCount(
                    "fb skipped: duplicate in last ${FacebookReelsConfig.RECENT_IDENTITY_HISTORY_SIZE} identities | " +
                        "author=${identity.author} | authorPattern=${identity.authorPattern} | " +
                        "caption=${identity.captionStatusLabel()} | key=${identity.normalizedKey()} | " +
                        "topFrac=${identity.formatTopFrac()} (waitMs=$waitMs)"
                )
                stopFbPendingCycleOnWorker()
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
                    stopFbPendingCycleOnWorker()
                } else {
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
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
                        stopFbPendingCycleOnWorker()
                    } else {
                        fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                    }
                    return
                }

                commitFbReelCountOnWorker(
                    identity = identity,
                    coreActionRoleCount = snapshot.rightColumn.coreActionRoleCount,
                    packageName = effectivePkg,
                    now = now,
                    stableMs = stableMs,
                    waitMs = waitMs,
                    reason = fbPendingReason
                )
            } else {
                if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS + FacebookReelsConfig.IDENTITY_STABILITY_MS) {
                    logReelCount(
                        "fb skipped: stability timeout | authorPattern=${identity.authorPattern} | " +
                            "key=${identity.normalizedKey()} (stableMs=$stableMs, waitMs=$waitMs)"
                    )
                    stopFbPendingCycleOnWorker()
                } else {
                    fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG_SERVICE, "Error polling Facebook Reels pending identity", e)
            if (waitMs >= FacebookReelsConfig.PENDING_MAX_WAIT_MS) {
                stopFbPendingCycleOnWorker()
            } else {
                fbWorkerHandler?.postDelayed(fbPendingPollRunnable, FacebookReelsConfig.POLL_INTERVAL_MS)
            }
        } finally {
            safeRecycle(liveRoot)
        }
    }

    private fun commitFbReelCountOnWorker(
        identity: FbReelIdentity,
        coreActionRoleCount: Int,
        packageName: String,
        now: Long,
        stableMs: Long,
        waitMs: Long,
        reason: String
    ) {
        recordRecentFbIdentityOnWorker(identity)
        lastCountedFbReelIdentity = identity
        lastFbCountTimeMs = now
        stopFbPendingCycleOnWorker()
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

    private fun recordRecentFbIdentityOnWorker(identity: FbReelIdentity) {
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

    private fun tryRefineLateFbCaptionOnWorker(candidate: FbReelIdentity, now: Long): Boolean {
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
                recordRecentFbIdentityOnWorker(candidate)
            }
            return true
        }
        if (last.captionPart.isNotEmpty() && candidate.captionPart.isEmpty()) {
            // Caption temporarily dropped on same author within 1s — do not double-count
            return true
        }
        return false
    }

    private fun isInRecentFbIdentitiesOnWorker(candidate: FbReelIdentity): Boolean {
        val key = candidate.normalizedKey()
        return fbRecentCountedIdentities.any { existing ->
            existing.normalizedKey() == key
        }
    }

    private fun checkFbDailyLimitIfNeeded(packageName: String) {
        if (cachedDailyProtectionEnabled && cachedTodayTotal >= cachedDailyGoal) {
            serviceScope.launch(Dispatchers.Main) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                showLimitReachedToast(packageName)
            }
        }
    }

    private fun scheduleResetFbReelsRuntimeState(
        preserveLastCountedIdentity: Boolean,
        reason: String
    ) {
        val shouldDispatch = fbInForeground || fbReelsState == ReelsState.ACTIVE || !preserveLastCountedIdentity
        fbInForeground = false
        if (!shouldDispatch) return

        val handler = synchronized(fbWorkerLock) { fbWorkerHandler }
        if (handler != null) {
            handler.post {
                resetFbReelsRuntimeStateOnWorker(preserveLastCountedIdentity, reason)
            }
        } else {
            val wasActive = fbReelsState == ReelsState.ACTIVE
            fbReelsState = ReelsState.INACTIVE
            updateFbReelsActive(false)
            if (wasActive) {
                logReelCount("fb state ACTIVE -> INACTIVE ($reason)")
            }
        }
    }

    private fun resetFbReelsRuntimeStateOnWorker(
        preserveLastCountedIdentity: Boolean,
        reason: String
    ) {
        val wasActive = fbReelsState == ReelsState.ACTIVE
        fbPendingEventEvalRunnable?.let { fbWorkerHandler?.removeCallbacks(it) }
        fbPendingEventEvalRunnable = null
        fbWorkerHandler?.removeCallbacks(fbActiveCheckRunnable)
        fbWorkerHandler?.removeCallbacks(fbInactiveCheckRunnable)
        stopFbPendingCycleOnWorker()
        fbPresentSinceMs = null
        fbMissingSinceMs = null
        fbIsFrozen = false
        fbReelsState = ReelsState.INACTIVE
        updateFbReelsActive(false)
        resetFbOverlayTrackingOnWorker()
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
        val message = com.example.utils.MotivationalMessages.getRandomRoastingMessage()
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

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val title = if (hour in 22..23 || hour in 0..5) {
            "🚨 GO TO SLEEP!"
        } else {
            "⚠️ SCROLL WARNING!"
        }

        val notification = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setContentTitle(title)
            .setContentText(message)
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
        observePreferencesAndStats()
        if (!isScreenReceiverRegistered) {
            try {
                registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
                isScreenReceiverRegistered = true
            } catch (e: Exception) {
                Log.e(TAG_SERVICE, "Error registering screen-off receiver", e)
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
        val wasFbActive = fbReelsState == ReelsState.ACTIVE
        shutdownFbWorker()
        if (wasFbActive) {
            logReelCount("fb state ACTIVE -> INACTIVE (service_destroyed)")
        }
        stopMonitoringService()
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        /** How often the overlay guard re-checks the screen (ms). */
        private const val LEAVE_WATCHDOG_INTERVAL_MS = 100L
        private const val OVERLAY_SHOW_STABLE_MS = 300L
        private const val OVERLAY_MISS_MIN_GAP_MS = 80L
        private const val OVERLAY_HIDE_MISS_THRESHOLD = 2
        private const val TAG_TREE_DUMP = "TreeDump"
        private const val TAG_REEL_COUNT = "ReelCount"
        private const val TAG_SERVICE = "ScrollService"

        @Volatile
        private var activeInstance: ScrollAccessibilityService? = null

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
