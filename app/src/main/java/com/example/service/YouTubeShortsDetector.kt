package com.example.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.utils.AdLabels
import java.util.Locale
import kotlin.math.abs

/**
 * Single centralized configuration for accessibility service filtering, adaptive guard/detection
 * loop timing, IPC throttling, bounded BFS limits, failure circuit-breaker, PerfStats, and
 * strict full-screen overlay-player thresholds across YouTube Shorts, Instagram Reels, and Facebook Reels.
 */
object OverlayPlayerConfig {
    // Accessibility service event & IPC tuning (mirrors res/xml/accessibility_service_config.xml)
    const val ACCESSIBILITY_EVENT_TYPES =
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOWS_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
            AccessibilityEvent.TYPE_VIEW_SCROLLED
    const val NOTIFICATION_TIMEOUT_MS = 150L

    // Adaptive guard / single background detection loop intervals
    const val GUARD_INTERVAL_NORMAL_MS = 250L
    const val GUARD_INTERVAL_BURST_MS = 100L
    const val BURST_DURATION_MS = 600L
    const val REFRESH_MIN_INTERVAL_MS = 300L

    // Bounded BFS tree inspection limits
    const val NODE_BUDGET = 600
    const val MAX_DEPTH = 28

    // Detection loop failure circuit-breaker & backoff
    const val FAILURE_LIMIT = 5
    const val FAILURE_WINDOW_MS = 600_000L // 10 minutes
    const val BACKOFF_MS = 1000L

    // PerfStats measurement & slow-scan warning thresholds
    const val SLOW_SCAN_WARN_MS = 16.0
    const val SLOW_SCAN_WARN_THROTTLE_MS = 5000L
    const val PERF_SUMMARY_INTERVAL_MS = 60_000L

    // Shared strict overlay-player thresholds
    const val MIN_PLAYER_WIDTH_FRAC = 0.90f
    const val MIN_PLAYER_HEIGHT_FRAC = 0.70f

    const val OVERLAY_SHOW_STABLE_MS = 300L
    const val OVERLAY_GUARD_INTERVAL_MS = GUARD_INTERVAL_NORMAL_MS
    const val OVERLAY_NO_WINDOW_HIDE_TICKS = 2
}

/**
 * Centralized YouTube Shorts layout-fingerprint & timing configuration.
 *
 * All spatial rules use screen FRACTIONS (never hardcoded pixels).
 */
object YouTubeShortsConfig {
    const val PACKAGE_NAME = "com.google.android.youtube"

    // Exact Shorts container IDs and negative signals (verified from real trees / reference)
    const val REEL_RECYCLER_VIEW_ID = "com.google.android.youtube:id/reel_recycler"
    const val REEL_PLAYER_PAGE_CONTENT_ID = "com.google.android.youtube:id/reel_player_page_content"
    const val YOUTUBE_LOGO_ID = "com.google.android.youtube:id/logo"
    const val ENGAGEMENT_PANEL_ID_NAME = "app_engagement_panel"
    const val DESIGN_BOTTOM_SHEET_ID_NAME = "design_bottom_sheet"

    // Right-side vertical action column bounds (screen fractions)
    // Nodes must be on the right edge (x > 0.80 * screenWidth), clickable, vertically stacked at ~same x.
    const val RIGHT_COL_MIN_X = 0.80f
    const val RIGHT_COL_MAX_X = 1.00f
    const val RIGHT_COL_MIN_Y = 0.22f
    const val RIGHT_COL_MAX_Y = 0.96f
    const val RIGHT_COL_MAX_BTN_WIDTH_FRAC = 0.22f
    const val RIGHT_COL_MAX_BTN_HEIGHT_FRAC = 0.14f
    const val RIGHT_COL_MIN_BUTTONS = 3
    const val RIGHT_COL_MIN_Y_GAP_FRAC = 0.030f
    const val RIGHT_COL_MAX_ADJACENT_Y_GAP_FRAC = 0.145f
    const val RIGHT_COL_MIN_VERTICAL_SPAN_FRAC = 0.14f
    const val RIGHT_COL_MAX_X_SPREAD_FRAC = 0.09f

    // Bottom-most Music icon geometry (small round/square button in lower right)
    const val MUSIC_MIN_CENTER_Y_FRAC = 0.55f
    const val MUSIC_MAX_WIDTH_FRAC = 0.18f
    const val MUSIC_MAX_HEIGHT_FRAC = 0.11f
    const val MUSIC_MIN_ASPECT_RATIO = 0.55f
    const val MUSIC_MAX_ASPECT_RATIO = 1.85f

    // Bottom navigation bar horizontal-row exclusion (prevents "You" tab from posing as Music icon)
    const val BOTTOM_BAR_MIN_TOP_FRAC = 0.88f
    const val BOTTOM_BAR_Y_TOLERANCE = 0.035f
    const val BOTTOM_BAR_MIN_HORIZONTAL_TABS = 3

    // Settled bottom-left identity extraction zone (strictly on-screen, settled channel/caption area)
    const val IDENTITY_MAX_LEFT_FRAC = 0.50f
    const val IDENTITY_MIN_TOP_FRAC = 0.75f
    const val IDENTITY_MAX_TOP_FRAC = 0.95f
    const val TITLE_PREFIX_LENGTH = 40

    // State machine & counting timing constants
    const val ACTIVE_DEBOUNCE_MS = 300L
    const val INACTIVE_DEBOUNCE_MS = 400L
    const val POLL_INTERVAL_MS = 100L
    const val IDENTITY_STABILITY_MS = 300L
    const val PENDING_MAX_WAIT_MS = 2000L
    const val LATE_CAPTION_WINDOW_MS = 1000L
    const val RECENT_IDENTITY_HISTORY_SIZE = 5
    const val IDENTITY_HISTORY_EXPIRE_MS = 30 * 60_000L
    const val USE_SCROLL_DIRECTION_FOR_SKIP = false
    const val COUNT_COOLDOWN_MS = 700L
    const val TREE_SCAN_MIN_INTERVAL_MS = 100L
    const val NON_SHORTS_LOG_THROTTLE_MS = 2000L
}

enum class YtRightColumnRole(val displayName: String) {
    MUSIC("Music"),
    REMIX("Remix"),
    SHARE("Share"),
    SAVE("Save"),
    COMMENT("Comment"),
    DISLIKE("Dislike"),
    LIKE("Like"),
    EXTRA("Action")
}

data class YtRightColNode(
    val rect: Rect,
    val leftFrac: Float,
    val topFrac: Float,
    val rightFrac: Float,
    val bottomFrac: Float,
    val centerXFrac: Float,
    val centerYFrac: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val aspectRatio: Float,
    val viewId: String,
    val className: String,
    val text: String,
    val contentDesc: String
)

data class YtAssignedRightColNode(
    val node: YtRightColNode,
    val role: YtRightColumnRole,
    val hintRole: YtRightColumnRole?,
    val confirmedByHint: Boolean
)

data class YtRightColumnAnalysis(
    val matched: Boolean,
    val rawCandidateCount: Int,
    val alignedNodesBottomToTop: List<YtAssignedRightColNode>,
    val rejectedRightNodes: List<Pair<YtRightColNode, String>>,
    val medianCenterXFrac: Float,
    val xSpreadFrac: Float,
    val verticalSpanFrac: Float,
    val musicNode: YtAssignedRightColNode?,
    val remixNode: YtAssignedRightColNode?,
    val shareNode: YtAssignedRightColNode?,
    val musicGeometryValid: Boolean,
    val yOrderValid: Boolean,
    val detectedOrderLabel: String,
    val reason: String
)

data class YtShortIdentity(
    val channel: String,
    val titlePart: String,
    val handleTopFrac: Float? = null,
    val captionDroppedReason: String? = null,
    val handleSource: String = ""
) {
    val isEmpty: Boolean
        get() = channel.isEmpty()

    /**
     * BUG 3: If no clean caption is available, key = handle only.
     * When a clean caption exists, key = handle|captionPrefix.
     */
    fun normalizedKey(): String {
        return if (titlePart.isNotEmpty()) "$channel|$titlePart" else channel
    }

    fun handleOnly(): YtShortIdentity = YtShortIdentity(
        channel = channel,
        titlePart = "",
        handleTopFrac = handleTopFrac,
        captionDroppedReason = captionDroppedReason ?: "handle_only",
        handleSource = handleSource
    )

    fun captionStatusLabel(): String {
        return if (titlePart.isNotEmpty()) {
            "clean:'$titlePart'"
        } else if (!captionDroppedReason.isNullOrEmpty()) {
            "dropped($captionDroppedReason)"
        } else {
            "dropped"
        }
    }

    fun formatTopFrac(): String {
        return handleTopFrac?.let { String.format(Locale.US, "%.3f", it) } ?: "n/a"
    }
}

data class YtShortsLayoutSnapshot(
    val isShortsLayout: Boolean,
    val hasReelRecycler: Boolean,
    val hasVisibleEditText: Boolean,
    val hasBlockingSheet: Boolean = false,
    val playerWidthFrac: Float = 0f,
    val playerHeightFrac: Float = 0f,
    val hasFullScreenPlayer: Boolean = false,
    val hasYoutubeLogo: Boolean = false,
    val selectedNonShortsTab: String = "",
    val isAd: Boolean = false,
    val adMatchedLabel: String = "",
    val rightColumn: YtRightColumnAnalysis,
    val identity: YtShortIdentity,
    val nodesVisited: Int = 0,
    val debugReason: String
) {
    fun overlayDebugMetrics(): String {
        val wPct = (playerWidthFrac * 100f).toInt()
        val hPct = (playerHeightFrac * 100f).toInt()
        val tab = selectedNonShortsTab.ifEmpty { "none" }
        return "container=${wPct}%x${hPct}% | rightCol=${rightColumn.matched} | logo=$hasYoutubeLogo | selectedTab=$tab"
    }
}

object YouTubeShortsDetector {

    private val GO_TO_CHANNEL_REGEX = Regex("""go\s+to\s+channel\s+(@[^\s,]+)""", RegexOption.IGNORE_CASE)
    private val SUBSCRIBE_TO_REGEX = Regex("""subscribe\s+to\s+(@[^\s,]+)""", RegexOption.IGNORE_CASE)
    private val HASHTAG_REGEX = Regex("""#[^\s#]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val PURE_NUMBER_REGEX = Regex("""^[\d.,\s]+[kmb]?$""", RegexOption.IGNORE_CASE)
    private val TIMESTAMP_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")

    private data class SettledBottomLeftNode(
        val leftFrac: Float,
        val topFrac: Float,
        val rightFrac: Float,
        val bottomFrac: Float,
        val isClickable: Boolean,
        val className: String,
        val viewId: String,
        val text: String,
        val contentDesc: String
    )

    private data class BottomTabCandidate(
        val leftFrac: Float,
        val centerYFrac: Float,
        val isSelected: Boolean,
        val label: String
    )

    private data class BfsQueueNode(
        val node: AccessibilityNodeInfo,
        val depth: Int,
        val isRoot: Boolean
    )

    private class TraversalState {
        var nodesVisited = 0
        var hasReelRecycler = false
        var hasVisibleEditText = false
        var hasBlockingSheet = false
        var hasYoutubeLogo = false
        var isAd = false
        var adMatchedLabel = ""
        var bestPlayerWFrac = 0f
        var bestPlayerHFrac = 0f
        var bestPlayerArea = 0f
        val rawRightCandidates = ArrayList<YtRightColNode>()
        val bottomClickableCenters = ArrayList<Pair<Float, Float>>()
        val bottomTabCandidates = ArrayList<BottomTabCandidate>()
        val settledBottomLeftNodes = ArrayList<SettledBottomLeftNode>()
    }

    fun evaluate(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): YtShortsLayoutSnapshot {
        if (screenW <= 0 || screenH <= 0) {
            val emptyCol = emptyRightColumnAnalysis("invalid screen dimensions")
            return YtShortsLayoutSnapshot(
                isShortsLayout = false,
                hasReelRecycler = false,
                hasVisibleEditText = false,
                hasBlockingSheet = false,
                rightColumn = emptyCol,
                identity = YtShortIdentity("", ""),
                nodesVisited = 0,
                debugReason = "invalid screen dimensions"
            )
        }

        val state = TraversalState()

        // ID-first fast reject: query reel_recycler directly before any tree traversal.
        val reelRecyclerNodes = try {
            root.findAccessibilityNodeInfosByViewId(YouTubeShortsConfig.REEL_RECYCLER_VIEW_ID)
        } catch (_: Exception) {
            null
        }
        try {
            if (!reelRecyclerNodes.isNullOrEmpty()) {
                val rect = Rect()
                for (reelNode in reelRecyclerNodes) {
                    state.nodesVisited++
                    val visible = try { reelNode.isVisibleToUser } catch (_: Exception) { false }
                    if (!visible) continue
                    reelNode.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0 &&
                        rect.right > 0 && rect.bottom > 0 &&
                        rect.left < screenW && rect.top < screenH
                    ) {
                        state.hasReelRecycler = true
                        val clippedWFrac = (rect.right.coerceIn(0, screenW) - rect.left.coerceIn(0, screenW)).toFloat() / screenW
                        val clippedHFrac = (rect.bottom.coerceIn(0, screenH) - rect.top.coerceIn(0, screenH)).toFloat() / screenH
                        val area = clippedWFrac * clippedHFrac
                        if (area > state.bestPlayerArea) {
                            state.bestPlayerArea = area
                            state.bestPlayerWFrac = clippedWFrac
                            state.bestPlayerHFrac = clippedHFrac
                        }
                    }
                }
            }
        } finally {
            if (reelRecyclerNodes != null) {
                for (reelNode in reelRecyclerNodes) {
                    safeRecycle(reelNode)
                }
            }
        }

        if (!state.hasReelRecycler) {
            return YtShortsLayoutSnapshot(
                isShortsLayout = false,
                hasReelRecycler = false,
                hasVisibleEditText = false,
                hasBlockingSheet = false,
                playerWidthFrac = 0f,
                playerHeightFrac = 0f,
                hasFullScreenPlayer = false,
                hasYoutubeLogo = false,
                selectedNonShortsTab = "",
                rightColumn = emptyRightColumnAnalysis("missing reel_recycler"),
                identity = YtShortIdentity("", ""),
                nodesVisited = state.nodesVisited,
                debugReason = "missing reel_recycler"
            )
        }

        traverseTreeBoundedBfs(
            root = root,
            screenW = screenW,
            screenH = screenH,
            state = state
        )

        val rightColumn = if (!state.hasVisibleEditText && !state.hasBlockingSheet && !state.hasYoutubeLogo) {
            analyzeRightColumn(state.rawRightCandidates, state.bottomClickableCenters)
        } else {
            emptyRightColumnAnalysis("aborted on negative signal")
        }
        val selectedNonShortsTab = detectSelectedNonShortsBottomTab(state.bottomTabCandidates)
        val hasFullScreenPlayer =
            state.bestPlayerWFrac >= OverlayPlayerConfig.MIN_PLAYER_WIDTH_FRAC &&
                state.bestPlayerHFrac >= OverlayPlayerConfig.MIN_PLAYER_HEIGHT_FRAC

        val isShortsLayout =
            !state.hasVisibleEditText &&
                !state.hasBlockingSheet &&
                !state.hasYoutubeLogo &&
                selectedNonShortsTab.isEmpty() &&
                state.hasReelRecycler &&
                hasFullScreenPlayer &&
                rightColumn.matched

        // Extract identity strictly from settled bottom-left on-screen nodes
        val identity = if (!state.hasVisibleEditText && !state.hasBlockingSheet && !state.hasYoutubeLogo) {
            extractSettledIdentity(state.settledBottomLeftNodes)
        } else {
            YtShortIdentity("", "")
        }

        val wPct = (state.bestPlayerWFrac * 100f).toInt()
        val hPct = (state.bestPlayerHFrac * 100f).toInt()
        val baseReason = when {
            state.hasVisibleEditText -> "visible EditText (search/comment input)"
            state.hasBlockingSheet -> "visible sheet (app_engagement_panel/design_bottom_sheet)"
            state.hasYoutubeLogo -> "YouTube top-bar logo visible"
            selectedNonShortsTab.isNotEmpty() -> "bottom tab '$selectedNonShortsTab' selected"
            !state.hasReelRecycler -> "missing reel_recycler"
            !hasFullScreenPlayer -> "player container too small (${wPct}%x${hPct}%)"
            !rightColumn.matched -> "missing Shorts right column (${rightColumn.reason})"
            else -> "Shorts matched (${wPct}%x${hPct}% + right column: ${rightColumn.detectedOrderLabel})"
        }
        val debugReason = if (isShortsLayout && identity.handleSource.isNotEmpty()) {
            "$baseReason | handleSource=${identity.handleSource}"
        } else {
            baseReason
        }

        return YtShortsLayoutSnapshot(
            isShortsLayout = isShortsLayout,
            hasReelRecycler = state.hasReelRecycler,
            hasVisibleEditText = state.hasVisibleEditText,
            hasBlockingSheet = state.hasBlockingSheet,
            playerWidthFrac = state.bestPlayerWFrac,
            playerHeightFrac = state.bestPlayerHFrac,
            hasFullScreenPlayer = hasFullScreenPlayer,
            hasYoutubeLogo = state.hasYoutubeLogo,
            selectedNonShortsTab = selectedNonShortsTab,
            isAd = state.isAd,
            adMatchedLabel = state.adMatchedLabel,
            rightColumn = rightColumn,
            identity = identity,
            nodesVisited = state.nodesVisited,
            debugReason = debugReason
        )
    }

    /**
     * Produces human-readable lines for TreeDump showing right-column nodes' bounds in fractions,
     * the detected bottom-to-top order, and the extracted settled-zone identity for verification.
     */
    fun formatDebugSummaryLines(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int
    ): List<String> {
        val snapshot = evaluate(root, screenW, screenH)
        val col = snapshot.rightColumn
        val lines = ArrayList<String>()

        lines.add("--- YT SHORTS FINGERPRINT & RIGHT COLUMN SUMMARY ---")
        lines.add(
            "ytShortsResult: isShortsLayout=${snapshot.isShortsLayout} | " +
                "reelRecyclerVisible=${snapshot.hasReelRecycler} | " +
                "hasFullScreenPlayer=${snapshot.hasFullScreenPlayer} | " +
                "${snapshot.overlayDebugMetrics()} | " +
                "isAd=${snapshot.isAd}(${snapshot.adMatchedLabel.ifEmpty { "none" }}) | " +
                "hasBlockingSheet=${snapshot.hasBlockingSheet} | " +
                "hasVisibleEditText=${snapshot.hasVisibleEditText}"
        )
        lines.add(
            "ytSettledIdentity: key=${snapshot.identity.normalizedKey()} | " +
                "handle=${snapshot.identity.channel.ifEmpty { "NONE" }} | " +
                "handleSource=${snapshot.identity.handleSource.ifEmpty { "none" }} | " +
                "handleTopFrac=${snapshot.identity.formatTopFrac()} | " +
                "caption='${snapshot.identity.titlePart}'"
        )
        lines.add("ytShortsReason: ${snapshot.debugReason}")
        lines.add(
            String.format(
                Locale.US,
                "ytRightColStats: rawCandidates=%d | alignedSlots=%d | medianCenterX=%.3f | xSpread=%.3f | verticalSpan=%.3f | musicGeomValid=%s | yOrderValid=%s",
                col.rawCandidateCount,
                col.alignedNodesBottomToTop.size,
                col.medianCenterXFrac,
                col.xSpreadFrac,
                col.verticalSpanFrac,
                col.musicGeometryValid,
                col.yOrderValid
            )
        )
        lines.add("ytDetectedOrder (bottom -> top): ${col.detectedOrderLabel}")

        val shareYStr = col.shareNode?.let { String.format(Locale.US, "%.3f", it.node.centerYFrac) } ?: "missing"
        val remixYStr = col.remixNode?.let { String.format(Locale.US, "%.3f", it.node.centerYFrac) } ?: "absent(optional)"
        val musicYStr = col.musicNode?.let { String.format(Locale.US, "%.3f", it.node.centerYFrac) } ?: "missing"
        lines.add(
            "ytYOrderCheck: shareY=$shareYStr < remixY=$remixYStr < musicY=$musicYStr | yOrderValid=${col.yOrderValid}"
        )

        if (col.alignedNodesBottomToTop.isEmpty()) {
            lines.add("ytRightColNodes (bottom -> top): NONE")
        } else {
            lines.add("ytRightColNodes (bottom -> top, screen fractions):")
            col.alignedNodesBottomToTop.forEachIndexed { idx, assigned ->
                val n = assigned.node
                val hintStr = assigned.hintRole?.displayName ?: "none"
                lines.add(
                    String.format(
                        Locale.US,
                        "  [%d] role=%s (hint=%s, confirmed=%s) | left=%.3f top=%.3f right=%.3f bottom=%.3f | cx=%.3f cy=%.3f w=%.3f h=%.3f ar=%.2f | id=%s | class=%s | text=%s | desc=%s",
                        idx,
                        assigned.role.displayName,
                        hintStr,
                        assigned.confirmedByHint,
                        n.leftFrac,
                        n.topFrac,
                        n.rightFrac,
                        n.bottomFrac,
                        n.centerXFrac,
                        n.centerYFrac,
                        n.widthFrac,
                        n.heightFrac,
                        n.aspectRatio,
                        n.viewId.ifEmpty { "null" },
                        n.className.ifEmpty { "null" },
                        n.text.replace("\n", "\\n").ifEmpty { "null" },
                        n.contentDesc.replace("\n", "\\n").ifEmpty { "null" }
                    )
                )
            }
        }

        if (col.rejectedRightNodes.isNotEmpty()) {
            lines.add("ytRightColFilteredOut (clickable nodes with x > 0.80 not in aligned column):")
            col.rejectedRightNodes.forEach { (n, reason) ->
                lines.add(
                    String.format(
                        Locale.US,
                        "  [excluded: %s] left=%.3f top=%.3f right=%.3f bottom=%.3f | cx=%.3f cy=%.3f w=%.3f h=%.3f | id=%s | desc=%s",
                        reason,
                        n.leftFrac,
                        n.topFrac,
                        n.rightFrac,
                        n.bottomFrac,
                        n.centerXFrac,
                        n.centerYFrac,
                        n.widthFrac,
                        n.heightFrac,
                        n.viewId.ifEmpty { "null" },
                        n.contentDesc.replace("\n", "\\n").ifEmpty { "null" }
                    )
                )
            }
        }
        lines.add("--- END YT SHORTS SUMMARY ---")
        return lines
    }

    private fun isBlockingSheetViewId(viewId: String): Boolean {
        if (viewId.isEmpty()) return false
        val idName = viewId.substringAfter(":id/", viewId)
        return idName == YouTubeShortsConfig.ENGAGEMENT_PANEL_ID_NAME ||
            idName == YouTubeShortsConfig.DESIGN_BOTTOM_SHEET_ID_NAME
    }

    private fun detectSelectedNonShortsBottomTab(candidates: List<BottomTabCandidate>): String {
        if (candidates.size < YouTubeShortsConfig.BOTTOM_BAR_MIN_HORIZONTAL_TABS) return ""
        for (tab in candidates) {
            if (!tab.isSelected) continue
            val lower = tab.label.trim().lowercase(Locale.US)
            if (lower.isEmpty() || lower.contains("shorts")) continue
            val isKnownNonShortsTab = lower == "home" ||
                lower == "subscriptions" ||
                lower == "you" ||
                lower == "library" ||
                lower == "explore" ||
                lower.startsWith("home") ||
                lower.startsWith("subscriptions") ||
                lower.startsWith("library")
            if (!isKnownNonShortsTab) continue

            val sameRowSlots = ArrayList<Float>()
            for (other in candidates) {
                if (abs(other.centerYFrac - tab.centerYFrac) <= YouTubeShortsConfig.BOTTOM_BAR_Y_TOLERANCE) {
                    if (sameRowSlots.none { existing -> abs(existing - other.leftFrac) < 0.08f }) {
                        sameRowSlots.add(other.leftFrac)
                    }
                }
            }
            if (sameRowSlots.size >= YouTubeShortsConfig.BOTTOM_BAR_MIN_HORIZONTAL_TABS &&
                sameRowSlots.any { it < 0.45f } &&
                sameRowSlots.any { it > 0.55f }
            ) {
                return lower
            }
        }
        return ""
    }

    private fun traverseTreeBoundedBfs(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        state: TraversalState
    ) {
        val queue = ArrayDeque<BfsQueueNode>()
        queue.addLast(BfsQueueNode(node = root, depth = 0, isRoot = true))

        try {
            while (queue.isNotEmpty() && state.nodesVisited < OverlayPlayerConfig.NODE_BUDGET) {
                val item = queue.removeFirst()
                val node = item.node
                try {
                    state.nodesVisited++

                    val isVisible = try { node.isVisibleToUser } catch (_: Exception) { false }
                    val cls = try { node.className?.toString() ?: "" } catch (_: Exception) { "" }
                    val viewId = try { node.viewIdResourceName ?: "" } catch (_: Exception) { "" }

                    if (isVisible) {
                        if (cls.contains("EditText", ignoreCase = true)) {
                            state.hasVisibleEditText = true
                            break
                        }
                        if (isBlockingSheetViewId(viewId)) {
                            state.hasBlockingSheet = true
                            break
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

                            if (viewId == YouTubeShortsConfig.YOUTUBE_LOGO_ID && topFrac < 0.25f) {
                                state.hasYoutubeLogo = true
                                break
                            }

                            if (viewId == YouTubeShortsConfig.REEL_RECYCLER_VIEW_ID ||
                                viewId == YouTubeShortsConfig.REEL_PLAYER_PAGE_CONTENT_ID
                            ) {
                                val clippedWFrac = (rect.right.coerceIn(0, screenW) - rect.left.coerceIn(0, screenW)).toFloat() / screenW
                                val clippedHFrac = (rect.bottom.coerceIn(0, screenH) - rect.top.coerceIn(0, screenH)).toFloat() / screenH
                                val area = clippedWFrac * clippedHFrac
                                if (area > state.bestPlayerArea) {
                                    state.bestPlayerArea = area
                                    state.bestPlayerWFrac = clippedWFrac
                                    state.bestPlayerHFrac = clippedHFrac
                                }
                                if (viewId == YouTubeShortsConfig.REEL_RECYCLER_VIEW_ID) {
                                    state.hasReelRecycler = true
                                }
                            }

                            val clickable = try { node.isClickable } catch (_: Exception) { false }
                            val selected = try { node.isSelected } catch (_: Exception) { false }
                            val text = try { node.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                            val desc = try { node.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }

                            val completelyOnScreen = rect.left >= 0 && rect.top >= 0 &&
                                rect.right <= screenW && rect.bottom <= screenH

                            if (!state.isAd &&
                                completelyOnScreen &&
                                leftFrac < 0.75f &&
                                topFrac >= 0.45f &&
                                bottomFrac <= 0.98f
                            ) {
                                val adLabel = AdLabels.matchAdLabel(text, desc)
                                if (adLabel != null) {
                                    state.isAd = true
                                    state.adMatchedLabel = adLabel
                                }
                            }

                            if (completelyOnScreen && topFrac >= YouTubeShortsConfig.BOTTOM_BAR_MIN_TOP_FRAC) {
                                if (clickable) {
                                    state.bottomClickableCenters.add(Pair(leftFrac, centerYFrac))
                                }
                                val label = desc.ifEmpty { text }
                                if ((clickable || selected) && label.isNotEmpty()) {
                                    state.bottomTabCandidates.add(
                                        BottomTabCandidate(
                                            leftFrac = leftFrac,
                                            centerYFrac = centerYFrac,
                                            isSelected = selected,
                                            label = label
                                        )
                                    )
                                }
                            }

                            if (clickable && completelyOnScreen && leftFrac > YouTubeShortsConfig.RIGHT_COL_MIN_X) {
                                val aspectRatio = w.toFloat() / h.toFloat()
                                state.rawRightCandidates.add(
                                    YtRightColNode(
                                        rect = rect,
                                        leftFrac = leftFrac,
                                        topFrac = topFrac,
                                        rightFrac = rightFrac,
                                        bottomFrac = bottomFrac,
                                        centerXFrac = centerXFrac,
                                        centerYFrac = centerYFrac,
                                        widthFrac = widthFrac,
                                        heightFrac = heightFrac,
                                        aspectRatio = aspectRatio,
                                        viewId = viewId,
                                        className = cls,
                                        text = text,
                                        contentDesc = desc
                                    )
                                )
                            }

                            if (completelyOnScreen &&
                                leftFrac < YouTubeShortsConfig.IDENTITY_MAX_LEFT_FRAC &&
                                topFrac >= YouTubeShortsConfig.IDENTITY_MIN_TOP_FRAC &&
                                topFrac <= YouTubeShortsConfig.IDENTITY_MAX_TOP_FRAC &&
                                (desc.isNotEmpty() || text.isNotEmpty()) &&
                                (clickable || isHandleCandidateText(desc, text))
                            ) {
                                state.settledBottomLeftNodes.add(
                                    SettledBottomLeftNode(
                                        leftFrac = leftFrac,
                                        topFrac = topFrac,
                                        rightFrac = rightFrac,
                                        bottomFrac = bottomFrac,
                                        isClickable = clickable,
                                        className = cls,
                                        viewId = viewId,
                                        text = text,
                                        contentDesc = desc
                                    )
                                )
                            }
                        }
                    }

                    if (item.depth < OverlayPlayerConfig.MAX_DEPTH) {
                        val childCount = try { node.childCount } catch (_: Exception) { 0 }
                        for (i in 0 until childCount) {
                            if (state.nodesVisited + queue.size >= OverlayPlayerConfig.NODE_BUDGET) break
                            val child = try { node.getChild(i) } catch (_: Exception) { null }
                            if (child != null) {
                                queue.addLast(BfsQueueNode(node = child, depth = item.depth + 1, isRoot = false))
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Continue traversal safely if a transient node fails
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

    // =========================================================================
    // PROBLEM E: RIGHT-SIDE COLUMN DETECTION & KEYWORD ROLE MAPPING
    // =========================================================================

    private fun analyzeRightColumn(
        rawCandidates: List<YtRightColNode>,
        bottomClickableCenters: List<Pair<Float, Float>>
    ): YtRightColumnAnalysis {
        if (rawCandidates.isEmpty()) {
            return emptyRightColumnAnalysis("no clickable nodes at x > 0.80")
        }

        val rejected = ArrayList<Pair<YtRightColNode, String>>()
        val inVerticalBand = ArrayList<YtRightColNode>()

        for (node in rawCandidates) {
            val isBottomNavBarTab = isPartOfHorizontalBottomBar(node, bottomClickableCenters)
            val isFeedCardMenuAnchor = node.viewId.contains("contextual_menu_anchor", ignoreCase = true)
            when {
                isBottomNavBarTab -> rejected.add(Pair(node, "bottom nav bar tab"))
                isFeedCardMenuAnchor -> rejected.add(Pair(node, "feed contextual_menu_anchor"))
                node.topFrac < YouTubeShortsConfig.RIGHT_COL_MIN_Y -> rejected.add(Pair(node, "above column top (y < 0.22)"))
                node.bottomFrac > YouTubeShortsConfig.RIGHT_COL_MAX_Y -> rejected.add(Pair(node, "below column bottom (y > 0.96)"))
                node.widthFrac > YouTubeShortsConfig.RIGHT_COL_MAX_BTN_WIDTH_FRAC -> rejected.add(Pair(node, "too wide"))
                node.heightFrac > YouTubeShortsConfig.RIGHT_COL_MAX_BTN_HEIGHT_FRAC -> rejected.add(Pair(node, "too tall"))
                else -> inVerticalBand.add(node)
            }
        }

        if (inVerticalBand.size < YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS) {
            return YtRightColumnAnalysis(
                matched = false,
                rawCandidateCount = rawCandidates.size,
                alignedNodesBottomToTop = emptyList(),
                rejectedRightNodes = rejected,
                medianCenterXFrac = 0f,
                xSpreadFrac = 0f,
                verticalSpanFrac = 0f,
                musicNode = null,
                remixNode = null,
                shareNode = null,
                musicGeometryValid = false,
                yOrderValid = false,
                detectedOrderLabel = "NONE",
                reason = "too few right-column candidates (${inVerticalBand.size} < ${YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS})"
            )
        }

        // Deduplicate nested clickable wrappers at the same Y position
        val deduped = deduplicateByVerticalPosition(inVerticalBand)

        // X-alignment check: keep nodes vertically stacked around the median centerX
        val sortedXs = deduped.map { it.centerXFrac }.sorted()
        val medianX = sortedXs[sortedXs.size / 2]

        val xAligned = ArrayList<YtRightColNode>()
        for (node in deduped) {
            if (abs(node.centerXFrac - medianX) <= YouTubeShortsConfig.RIGHT_COL_MAX_X_SPREAD_FRAC) {
                xAligned.add(node)
            } else {
                rejected.add(Pair(node, "x misaligned from median"))
            }
        }

        // Sort BOTTOM to TOP (descending centerYFrac) and extract the tight contiguous vertical column cluster
        xAligned.sortByDescending { it.centerYFrac }
        val aligned = selectTightestVerticalCluster(xAligned, rejected)

        if (aligned.size < YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS) {
            return YtRightColumnAnalysis(
                matched = false,
                rawCandidateCount = rawCandidates.size,
                alignedNodesBottomToTop = emptyList(),
                rejectedRightNodes = rejected,
                medianCenterXFrac = medianX,
                xSpreadFrac = 0f,
                verticalSpanFrac = 0f,
                musicNode = null,
                remixNode = null,
                shareNode = null,
                musicGeometryValid = false,
                yOrderValid = false,
                detectedOrderLabel = "NONE",
                reason = "too few tightly stacked x-aligned right-column buttons (${aligned.size} < ${YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS})"
            )
        }

        val minX = aligned.minOf { it.centerXFrac }
        val maxX = aligned.maxOf { it.centerXFrac }
        val xSpread = maxX - minX
        val bottomMostY = aligned.first().centerYFrac
        val topMostY = aligned.last().centerYFrac
        val verticalSpan = bottomMostY - topMostY

        // Language-independent guard against repeated list-item 3-dot buttons
        val nonEmptyDescs = aligned.map { it.contentDesc.lowercase(Locale.US) }.filter { it.isNotEmpty() }
        val allIdenticalDesc = nonEmptyDescs.size >= YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS &&
            nonEmptyDescs.distinct().size == 1
        val nonEmptyIds = aligned.map { it.viewId }.filter { it.isNotEmpty() }
        val allIdenticalId = nonEmptyIds.size >= YouTubeShortsConfig.RIGHT_COL_MIN_BUTTONS &&
            nonEmptyIds.distinct().size == 1

        // Assign roles bottom -> top: honor contentDescription keywords directly; fall back to geometry when no keyword matches
        val assigned = assignRolesBottomToTop(aligned)
        val musicNode = assigned.firstOrNull { it.role == YtRightColumnRole.MUSIC }
        val remixNode = assigned.firstOrNull { it.role == YtRightColumnRole.REMIX }
        val shareNode = assigned.firstOrNull { it.role == YtRightColumnRole.SHARE }

        val musicGeometryValid = musicNode != null && isValidMusicIconGeometry(musicNode.node)
        val yOrderValid = when {
            musicNode == null || shareNode == null -> false
            remixNode != null ->
                shareNode.node.centerYFrac < remixNode.node.centerYFrac &&
                    remixNode.node.centerYFrac < musicNode.node.centerYFrac
            else ->
                shareNode.node.centerYFrac < musicNode.node.centerYFrac
        }

        val detectedOrderLabel = assigned.joinToString(" -> ") { item ->
            if (item.confirmedByHint) "${item.role.displayName}*" else item.role.displayName
        }

        val spanValid = verticalSpan >= YouTubeShortsConfig.RIGHT_COL_MIN_VERTICAL_SPAN_FRAC
        val notRepeatedListMenus = !allIdenticalDesc && !allIdenticalId
        // Detection rule unchanged: right column + Share + Music (Remix, Save, Dislike are all optional)
        val matched = notRepeatedListMenus && spanValid && musicGeometryValid && shareNode != null && yOrderValid

        val reason = when {
            !notRepeatedListMenus -> "rejected: repeated identical right-edge list buttons"
            !spanValid -> String.format(Locale.US, "right-column vertical span too small (%.3f)", verticalSpan)
            !musicGeometryValid -> "bottom-most right-column node failed Music icon geometry"
            shareNode == null -> "Share slot missing above Music icon"
            !yOrderValid -> "invalid vertical order (expected Share.y < [Remix.y] < Music.y)"
            else -> "right-side vertical column matched ($detectedOrderLabel)"
        }

        return YtRightColumnAnalysis(
            matched = matched,
            rawCandidateCount = rawCandidates.size,
            alignedNodesBottomToTop = assigned,
            rejectedRightNodes = rejected,
            medianCenterXFrac = medianX,
            xSpreadFrac = xSpread,
            verticalSpanFrac = verticalSpan,
            musicNode = musicNode,
            remixNode = remixNode,
            shareNode = shareNode,
            musicGeometryValid = musicGeometryValid,
            yOrderValid = yOrderValid,
            detectedOrderLabel = detectedOrderLabel,
            reason = reason
        )
    }

    private fun selectTightestVerticalCluster(
        sortedBottomToTop: List<YtRightColNode>,
        rejected: MutableList<Pair<YtRightColNode, String>>
    ): List<YtRightColNode> {
        if (sortedBottomToTop.isEmpty()) return emptyList()

        val clusters = ArrayList<MutableList<YtRightColNode>>()
        var current = ArrayList<YtRightColNode>()
        current.add(sortedBottomToTop[0])
        clusters.add(current)

        for (i in 1 until sortedBottomToTop.size) {
            val prev = sortedBottomToTop[i - 1]
            val curr = sortedBottomToTop[i]
            val gap = prev.centerYFrac - curr.centerYFrac
            if (gap <= YouTubeShortsConfig.RIGHT_COL_MAX_ADJACENT_Y_GAP_FRAC) {
                current.add(curr)
            } else {
                current = ArrayList()
                current.add(curr)
                clusters.add(current)
            }
        }

        val bestCluster = clusters.maxWithOrNull(
            compareBy<List<YtRightColNode>> { it.size }
                .thenBy { it.first().centerYFrac }
        ) ?: emptyList()

        if (clusters.size > 1) {
            for (cluster in clusters) {
                if (cluster !== bestCluster) {
                    for (node in cluster) {
                        rejected.add(
                            Pair(
                                node,
                                "outside tight vertical cluster (gap > ${YouTubeShortsConfig.RIGHT_COL_MAX_ADJACENT_Y_GAP_FRAC})"
                            )
                        )
                    }
                }
            }
        }
        return bestCluster
    }

    private fun isPartOfHorizontalBottomBar(
        node: YtRightColNode,
        bottomClickableCenters: List<Pair<Float, Float>>
    ): Boolean {
        if (node.topFrac < YouTubeShortsConfig.BOTTOM_BAR_MIN_TOP_FRAC) return false
        val sameRowLeftSlots = ArrayList<Float>()
        for ((leftFrac, cy) in bottomClickableCenters) {
            if (abs(cy - node.centerYFrac) <= YouTubeShortsConfig.BOTTOM_BAR_Y_TOLERANCE) {
                val distinctX = sameRowLeftSlots.none { existingLeft -> abs(existingLeft - leftFrac) < 0.08f }
                if (distinctX) {
                    sameRowLeftSlots.add(leftFrac)
                }
            }
        }
        return sameRowLeftSlots.size >= YouTubeShortsConfig.BOTTOM_BAR_MIN_HORIZONTAL_TABS &&
            sameRowLeftSlots.any { it < 0.50f }
    }

    private fun deduplicateByVerticalPosition(candidates: List<YtRightColNode>): List<YtRightColNode> {
        val sorted = candidates.sortedByDescending { it.centerYFrac }
        val result = ArrayList<YtRightColNode>()
        for (candidate in sorted) {
            val existingIdx = result.indexOfFirst { existing ->
                abs(existing.centerYFrac - candidate.centerYFrac) < YouTubeShortsConfig.RIGHT_COL_MIN_Y_GAP_FRAC
            }
            if (existingIdx == -1) {
                result.add(candidate)
            } else {
                val existing = result[existingIdx]
                if (nodeInformativenessScore(candidate) > nodeInformativenessScore(existing)) {
                    result[existingIdx] = candidate
                }
            }
        }
        return result
    }

    private fun nodeInformativenessScore(node: YtRightColNode): Int {
        var score = 0
        if (detectOptionalHintRole(node) != null) score += 8
        if (node.viewId.isNotEmpty()) score += 4
        if (node.contentDesc.isNotEmpty()) score += 2
        if (node.widthFrac <= 0.16f && node.heightFrac <= 0.09f) score += 1
        return score
    }

    /**
     * PROBLEM E: Map right-column roles directly from contentDescription keywords when present
     * ("like this video" -> Like, "comments" -> Comment, "Save" -> Save, "Share" -> Share,
     * "Remix" -> Remix, "See more videos using this sound" -> Music).
     * Dislike, Save, and Remix are optional.
     * When a node has no keyword hint (e.g. non-English locale), fall back to bottom-to-top geometry.
     */
    private fun assignRolesBottomToTop(slotsBottomToTop: List<YtRightColNode>): List<YtAssignedRightColNode> {
        val hints = slotsBottomToTop.map { detectOptionalHintRole(it) }

        val shareHintIndex = hints.indexOfFirst { it == YtRightColumnRole.SHARE }
        val remixHintIndex = hints.indexOfFirst { it == YtRightColumnRole.REMIX }
        val saveHintIndex = hints.indexOfFirst { it == YtRightColumnRole.SAVE }

        val hasRemixSlot: Boolean = when {
            remixHintIndex >= 1 -> true
            shareHintIndex == 2 -> true
            shareHintIndex == 1 -> false
            saveHintIndex != -1 -> false
            else -> slotsBottomToTop.size >= 6
        }

        val fallbackSequence = if (hasRemixSlot) {
            listOf(
                YtRightColumnRole.MUSIC,
                YtRightColumnRole.REMIX,
                YtRightColumnRole.SHARE,
                YtRightColumnRole.COMMENT,
                YtRightColumnRole.DISLIKE,
                YtRightColumnRole.LIKE
            )
        } else {
            listOf(
                YtRightColumnRole.MUSIC,
                YtRightColumnRole.SHARE,
                YtRightColumnRole.COMMENT,
                YtRightColumnRole.DISLIKE,
                YtRightColumnRole.LIKE
            )
        }

        val claimedByHint = hints.filterNotNull().toSet()

        return slotsBottomToTop.mapIndexed { idx, node ->
            val hint = hints[idx]
            val role = if (hint != null) {
                hint
            } else {
                val positional = fallbackSequence.getOrElse(idx) { YtRightColumnRole.EXTRA }
                if (positional != YtRightColumnRole.EXTRA && positional in claimedByHint) {
                    YtRightColumnRole.EXTRA
                } else {
                    positional
                }
            }
            YtAssignedRightColNode(
                node = node,
                role = role,
                hintRole = hint,
                confirmedByHint = (hint != null && hint == role)
            )
        }
    }

    private fun isValidMusicIconGeometry(node: YtRightColNode): Boolean {
        return node.centerYFrac >= YouTubeShortsConfig.MUSIC_MIN_CENTER_Y_FRAC &&
            node.widthFrac <= YouTubeShortsConfig.MUSIC_MAX_WIDTH_FRAC &&
            node.heightFrac <= YouTubeShortsConfig.MUSIC_MAX_HEIGHT_FRAC &&
            node.aspectRatio in YouTubeShortsConfig.MUSIC_MIN_ASPECT_RATIO..YouTubeShortsConfig.MUSIC_MAX_ASPECT_RATIO
    }

    /**
     * Keyword role mapping (optional — geometry fallback handles non-English locales).
     * Exact keywords prioritized:
     * - "See more videos using this sound" -> Music
     * - "Remix" -> Remix
     * - "Share" -> Share
     * - "Save" -> Save
     * - "comments" -> Comment
     * - "dislike" -> Dislike (checked before Like!)
     * - "like this video" -> Like
     */
    private fun detectOptionalHintRole(node: YtRightColNode): YtRightColumnRole? {
        val id = node.viewId.lowercase(Locale.US)
        val desc = node.contentDesc.lowercase(Locale.US)
        val text = node.text.lowercase(Locale.US)

        return when {
            desc.contains("see more videos using this sound") ||
                desc.contains("using this sound") ||
                id.contains("pivot") || id.contains("sound") || id.contains("audio") || id.contains("music") ||
                desc.contains("sound") || desc.contains("audio") || desc.contains("music") ->
                YtRightColumnRole.MUSIC

            desc.contains("remix") || text == "remix" || id.contains("remix") ->
                YtRightColumnRole.REMIX

            desc.contains("share") || text == "share" || id.contains("share") ->
                YtRightColumnRole.SHARE

            desc.contains("save") || text == "save" || id.contains("save") ->
                YtRightColumnRole.SAVE

            desc.contains("comments") || desc.contains("comment") || id.contains("comment") ->
                YtRightColumnRole.COMMENT

            desc.contains("dislike") || id.contains("dislike") ->
                YtRightColumnRole.DISLIKE

            desc.contains("like this video") || desc.contains("like") || id.contains("like") ->
                YtRightColumnRole.LIKE

            else -> null
        }
    }

    // =========================================================================
    // PROBLEM D: STRICT SETTLED-ZONE IDENTITY EXTRACTION
    // =========================================================================

    private fun isHandleCandidateText(desc: String, text: String): Boolean {
        return desc.startsWith("@") ||
            text.startsWith("@") ||
            GO_TO_CHANNEL_REGEX.containsMatchIn(desc) ||
            GO_TO_CHANNEL_REGEX.containsMatchIn(text) ||
            SUBSCRIBE_TO_REGEX.containsMatchIn(desc) ||
            SUBSCRIBE_TO_REGEX.containsMatchIn(text)
    }

    /**
     * Extracts YouTube Short identity from visible, fully on-screen nodes
     * in the settled bottom-left zone (leftFrac < 0.50, topFrac in 0.75..0.95).
     *
     * Handle priority (lower number wins; ties broken by proximity to topFrac = 0.83):
     * 1. Button with contentDescription starting with "@" ("button")
     * 2/3. "Go to channel @name" (Button = 2, non-Button = 3) ("go_to_channel")
     * 4. Non-Button node (e.g., ViewGroup/TextView) with desc or text starting with "@" ("plain_text")
     * 5. Button with text starting with "@" ("button")
     * 6. "Subscribe to @name" fallback ("subscribe_btn")
     *
     * Caption uses clickable nodes only, filtering out subscribe/join/auto-dubbed/seekbar/music/numeric labels.
     */
    private fun extractSettledIdentity(nodes: List<SettledBottomLeftNode>): YtShortIdentity {
        if (nodes.isEmpty()) {
            return YtShortIdentity(channel = "", titlePart = "", handleTopFrac = null)
        }

        // 1. Find channel handle (do NOT apply caption ignore filtering here so "Subscribe to @..." works as fallback)
        var chosenHandleNode: SettledBottomLeftNode? = null
        var chosenHandle = ""
        var chosenHandleSource = ""
        var bestHandlePriority = Int.MAX_VALUE

        for (node in nodes) {
            val desc = node.contentDesc.trim()
            val text = node.text.trim()
            val isButton = node.className.contains("Button", ignoreCase = true)

            var candidateHandle: String? = null
            var candidateSource = ""
            var priority = Int.MAX_VALUE

            // Priority 1: Button whose contentDescription starts with "@"
            if (isButton && desc.startsWith("@")) {
                candidateHandle = normalizeHandleToken(desc)
                if (candidateHandle.isNotEmpty()) {
                    candidateSource = "button"
                    priority = 1
                }
            }

            // Priority 2/3: "Go to channel @name"
            if (candidateHandle.isNullOrEmpty()) {
                val goToMatch = GO_TO_CHANNEL_REGEX.find(desc) ?: GO_TO_CHANNEL_REGEX.find(text)
                if (goToMatch != null) {
                    val token = normalizeHandleToken(goToMatch.groupValues[1])
                    if (token.isNotEmpty()) {
                        candidateHandle = token
                        candidateSource = "go_to_channel"
                        priority = if (isButton) 2 else 3
                    }
                }
            }

            // Priority 4: Any non-Button node (including non-clickable ViewGroup) with desc or text starting with "@"
            if (candidateHandle.isNullOrEmpty() && !isButton) {
                val rawAt = when {
                    desc.startsWith("@") -> desc
                    text.startsWith("@") -> text
                    else -> ""
                }
                if (rawAt.isNotEmpty()) {
                    val token = normalizeHandleToken(rawAt)
                    if (token.isNotEmpty()) {
                        candidateHandle = token
                        candidateSource = "plain_text"
                        priority = 4
                    }
                }
            }

            // Priority 5: Button whose text starts with "@"
            if (candidateHandle.isNullOrEmpty() && isButton && text.startsWith("@")) {
                val token = normalizeHandleToken(text)
                if (token.isNotEmpty()) {
                    candidateHandle = token
                    candidateSource = "button"
                    priority = 5
                }
            }

            // Priority 6: Fallback "Subscribe to @name."
            if (candidateHandle.isNullOrEmpty()) {
                val subMatch = SUBSCRIBE_TO_REGEX.find(desc) ?: SUBSCRIBE_TO_REGEX.find(text)
                if (subMatch != null) {
                    val token = normalizeHandleToken(subMatch.groupValues[1])
                    if (token.isNotEmpty()) {
                        candidateHandle = token
                        candidateSource = "subscribe_btn"
                        priority = 6
                    }
                }
            }

            if (!candidateHandle.isNullOrEmpty()) {
                val isBetter = priority < bestHandlePriority ||
                    (priority == bestHandlePriority && chosenHandleNode != null &&
                        abs(node.topFrac - 0.83f) < abs(chosenHandleNode.topFrac - 0.83f))
                if (isBetter) {
                    bestHandlePriority = priority
                    chosenHandle = candidateHandle
                    chosenHandleSource = candidateSource
                    chosenHandleNode = node
                }
            }
        }

        if (chosenHandle.isEmpty()) {
            return YtShortIdentity(channel = "", titlePart = "", handleTopFrac = null)
        }

        // 2. Find caption: clickable View in the same settled zone with long contentDescription
        //    BUG 3: Ignore seekbar time ("minutes" + "seconds"), music ticker (" · "),
        //    "Subscribe", "Join this channel", "Auto-dubbed", "Sponsored", and numeric labels.
        var bestCaption = ""
        var lastDropReason: String? = null
        for (node in nodes) {
            if (node === chosenHandleNode) continue
            if (!node.isClickable) continue

            val raw = node.contentDesc.trim().ifEmpty { node.text.trim() }
            if (raw.isEmpty()) continue
            if (raw.startsWith("@")) continue
            if (GO_TO_CHANNEL_REGEX.containsMatchIn(raw)) continue
            if (SUBSCRIBE_TO_REGEX.containsMatchIn(raw)) {
                lastDropReason = "subscribe"
                continue
            }

            val dropReason = captionDropReason(raw)
            if (dropReason != null) {
                lastDropReason = dropReason
                continue
            }

            val cleaned = cleanCaptionPrefix(raw)
            if (cleaned.isEmpty()) {
                lastDropReason = "empty_after_hashtag_strip"
                continue
            }
            val cleanedDropReason = captionDropReason(cleaned)
            if (cleanedDropReason != null) {
                lastDropReason = cleanedDropReason
                continue
            }
            if (cleaned == chosenHandle || cleaned == chosenHandle.removePrefix("@")) continue

            // Prefer the longest descriptive caption text in the settled area
            if (cleaned.length > bestCaption.length) {
                bestCaption = cleaned
            }
        }

        val captionPrefix = bestCaption.take(YouTubeShortsConfig.TITLE_PREFIX_LENGTH).trim()
        return YtShortIdentity(
            channel = chosenHandle,
            titlePart = captionPrefix,
            handleTopFrac = chosenHandleNode?.topFrac,
            captionDroppedReason = if (captionPrefix.isEmpty()) (lastDropReason ?: "none") else null,
            handleSource = chosenHandleSource
        )
    }

    private fun normalizeHandleToken(raw: String): String {
        val token = raw.trim()
            .substringBefore(" ")
            .substringBefore(",")
            .substringBefore("\n")
            .substringBefore("\t")
            .trim()
            .trimEnd('.', ',', ';', ':')
            .lowercase(Locale.US)
        return if (token.startsWith("@") && token.length > 1) {
            token.take(40)
        } else {
            ""
        }
    }

    private fun cleanCaptionPrefix(raw: String): String {
        val withoutHashtags = HASHTAG_REGEX.replace(raw, " ")
        val collapsed = WHITESPACE_REGEX.replace(withoutHashtags, " ").trim()
        if (collapsed.isEmpty()) return ""
        if (PURE_NUMBER_REGEX.matches(collapsed) || TIMESTAMP_REGEX.matches(collapsed)) return ""
        return collapsed.lowercase(Locale.US)
    }

    /**
     * BUG 3: Returns a short drop reason if this text must be ignored as a Shorts caption,
     * or null if it is a valid caption candidate.
     */
    private fun captionDropReason(raw: String): String? {
        val clean = raw.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return "empty"
        // Video seekbar/time accessibility text (e.g. "0 minutes 0 seconds of 0 minutes 11 seconds")
        if (clean.contains("minute") && clean.contains("second")) return "seekbar_time"
        // Music/sound ticker (e.g. "Original sound · Artist" or "Song · Singer")
        if (raw.contains(" · ") || raw.contains("\u00B7") ||
            clean.contains("original sound") || clean.contains("using this sound")
        ) {
            return "music_ticker"
        }
        if (clean.contains("subscribe")) return "subscribe"
        if (clean.contains("join this channel")) return "join_channel"
        if (clean.contains("auto-dubbed")) return "auto_dubbed"
        if (clean.contains("sponsored") || AdLabels.matchAdLabel(raw, "") != null) return "sponsored"
        if (PURE_NUMBER_REGEX.matches(clean) || TIMESTAMP_REGEX.matches(clean)) return "numeric"
        if (clean == "join" ||
            clean == "shorts" ||
            clean == "remix" ||
            clean == "share" ||
            clean == "save" ||
            clean == "like" ||
            clean == "dislike" ||
            clean == "comments"
        ) {
            return "ui_action"
        }
        return null
    }

    private fun emptyRightColumnAnalysis(reason: String): YtRightColumnAnalysis {
        return YtRightColumnAnalysis(
            matched = false,
            rawCandidateCount = 0,
            alignedNodesBottomToTop = emptyList(),
            rejectedRightNodes = emptyList(),
            medianCenterXFrac = 0f,
            xSpreadFrac = 0f,
            verticalSpanFrac = 0f,
            musicNode = null,
            remixNode = null,
            shareNode = null,
            musicGeometryValid = false,
            yOrderValid = false,
            detectedOrderLabel = "NONE",
            reason = reason
        )
    }

    private fun safeRecycle(node: AccessibilityNodeInfo?) {
        if (node == null) return
        try {
            @Suppress("DEPRECATION")
            node.recycle()
        } catch (_: Exception) {
        }
    }
}
