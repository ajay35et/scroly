package com.example.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import kotlin.math.abs

/**
 * Per-package configuration for Facebook main app (com.facebook.katana) and Facebook Lite (com.facebook.lite).
 *
 * Resource ID sets intentionally start EMPTY; geometry-first detection is primary, and exact
 * IDs can be populated later after inspecting real TreeDump logs.
 */
data class FacebookPackageConfig(
    val profileName: String,
    val packageName: String,
    // Config list of Reels view IDs (starts empty — fill after inspecting Facebook TreeDump)
    val reelViewIds: Set<String> = emptySet(),
    // Optional view IDs for comments / share / bottom sheets (starts empty — geometry/EditText also detects sheets)
    val freezeSheetViewIds: Set<String> = emptySet(),
    // Screen-fraction geometry thresholds
    val rightColMinX: Float = 0.80f,
    val rightColMinY: Float = 0.22f,
    val rightColMaxY: Float = 0.98f,
    val rightColMaxBtnWidthFrac: Float = 0.22f,
    val rightColMaxBtnHeightFrac: Float = 0.15f,
    val rightColMinButtons: Int = 3,
    val rightColMinYGapFrac: Float = 0.025f,
    val rightColMaxAdjacentYGapFrac: Float = 0.18f,
    val rightColMinVerticalSpanFrac: Float = 0.08f,
    val rightColMaxXSpreadFrac: Float = 0.10f,
    val bottomLeftMaxLeftFrac: Float = 0.60f,
    val bottomLeftMinTopFrac: Float = 0.65f,
    val bottomLeftMaxTopFrac: Float = 0.99f,
    // FIX 1 & FIX 2 specific zones
    val authorMaxLeftFrac: Float = 0.60f,
    val authorMinTopFrac: Float = 0.80f,
    val authorMaxTopFrac: Float = 0.97f,
    val captionMaxLeftFrac: Float = 0.15f,
    val captionMinTopFrac: Float = 0.90f
)

object FacebookReelsConfig {
    const val PACKAGE_MAIN = "com.facebook.katana"
    const val PACKAGE_LITE = "com.facebook.lite"

    val MAIN_CONFIG = FacebookPackageConfig(
        profileName = "facebook_main",
        packageName = PACKAGE_MAIN,
        reelViewIds = emptySet(),
        freezeSheetViewIds = emptySet()
    )

    val LITE_CONFIG = FacebookPackageConfig(
        profileName = "facebook_lite",
        packageName = PACKAGE_LITE,
        reelViewIds = emptySet(),
        freezeSheetViewIds = emptySet(),
        // Facebook Lite occasionally uses slightly wider/taller touch targets on compact screens
        rightColMaxBtnWidthFrac = 0.24f,
        rightColMaxBtnHeightFrac = 0.16f
    )

    val SUPPORTED_PACKAGES: Set<String> = setOf(PACKAGE_MAIN, PACKAGE_LITE)

    fun isSupportedFacebookPackage(packageName: String): Boolean {
        val lower = packageName.lowercase(Locale.US)
        return lower == PACKAGE_MAIN || lower == PACKAGE_LITE
    }

    fun configForPackage(packageName: String): FacebookPackageConfig {
        return if (packageName.equals(PACKAGE_LITE, ignoreCase = true)) {
            LITE_CONFIG
        } else {
            MAIN_CONFIG
        }
    }

    // Bottom/top horizontal navigation bar exclusion (prevents nav bar tabs from posing as Reels buttons)
    const val HORIZONTAL_BAR_Y_TOLERANCE = 0.035f
    const val HORIZONTAL_BAR_MIN_ITEMS = 3

    // Identity & state machine timing constants
    const val CAPTION_PREFIX_LENGTH = 40
    const val MAX_TRAVERSAL_NODES = OverlayPlayerConfig.NODE_BUDGET
    const val ACTIVE_DEBOUNCE_MS = 300L
    const val INACTIVE_DEBOUNCE_MS = 400L
    const val POLL_INTERVAL_MS = 100L
    const val IDENTITY_STABILITY_MS = 300L
    const val PENDING_MAX_WAIT_MS = 2000L
    const val LATE_CAPTION_WINDOW_MS = 1000L
    const val RECENT_IDENTITY_HISTORY_SIZE = 3
    const val COUNT_COOLDOWN_MS = 700L
    const val TREE_SCAN_MIN_INTERVAL_MS = 100L
    const val NON_REELS_LOG_THROTTLE_MS = 2000L
}

enum class FbRightColumnRole(val displayName: String) {
    LIKE("Like"),
    COMMENT("Comment"),
    SHARE("Share"),
    SAVE("Save"),
    MORE("More"),
    AUDIO("Audio"),
    ACTION("Action")
}

data class FbRightColNode(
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
    val text: String,
    val contentDesc: String
)

data class FbAssignedRightColNode(
    val node: FbRightColNode,
    val role: FbRightColumnRole,
    val confirmedByKeyword: Boolean
)

data class FbRightColumnAnalysis(
    val matched: Boolean,
    val rawCandidateCount: Int,
    val alignedNodesBottomToTop: List<FbAssignedRightColNode>,
    val rejectedRightNodes: List<Pair<FbRightColNode, String>>,
    val medianCenterXFrac: Float,
    val xSpreadFrac: Float,
    val verticalSpanFrac: Float,
    val keywordConfirmCount: Int,
    val coreActionRoleCount: Int,
    val detectedOrderLabel: String,
    val reason: String
) {
    val hasCoreActionRoles: Boolean
        get() = coreActionRoleCount >= 3
}

data class FbReelIdentity(
    val author: String,
    val captionPart: String,
    val authorPattern: String = "none",
    val authorTopFrac: Float? = null,
    val captionDroppedReason: String? = null
) {
    val isEmpty: Boolean
        get() = author.isEmpty()

    val hasValidAuthor: Boolean
        get() = author.isNotEmpty() && authorPattern != "none"

    fun normalizedKey(): String {
        return if (captionPart.isNotEmpty()) "$author|$captionPart" else author
    }

    fun captionStatusLabel(): String {
        return if (captionPart.isNotEmpty()) {
            "clean:'$captionPart'"
        } else if (!captionDroppedReason.isNullOrEmpty()) {
            "dropped($captionDroppedReason)"
        } else {
            "dropped"
        }
    }

    fun formatTopFrac(): String {
        return authorTopFrac?.let { String.format(Locale.US, "%.3f", it) } ?: "n/a"
    }
}

data class FbReelsLayoutSnapshot(
    val packageName: String,
    val profileName: String,
    val isReelsLayout: Boolean,
    val isSheetFrozen: Boolean,
    val freezeReason: String,
    val excludedScreenReason: String,
    val isAd: Boolean,
    val adMatchedLabel: String,
    val hasConfiguredReelId: Boolean,
    val hasFullScreenContainer: Boolean,
    val containerWidthFrac: Float = 0f,
    val containerHeightFrac: Float = 0f,
    val selectedNonReelsTab: String = "",
    val hasBottomLeftArea: Boolean,
    val rightColumn: FbRightColumnAnalysis,
    val identity: FbReelIdentity,
    val nodesVisited: Int,
    val debugReason: String
) {
    fun overlayDebugMetrics(): String {
        val wPct = (containerWidthFrac * 100f).toInt()
        val hPct = (containerHeightFrac * 100f).toInt()
        val tab = selectedNonReelsTab.ifEmpty { "none" }
        return "container=${wPct}%x${hPct}% | rightCol=${rightColumn.matched} | logo=false | selectedTab=$tab"
    }
}

object FacebookReelsDetector {

    private val HASHTAG_REGEX = Regex("""#[^\s#]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val PURE_NUMBER_REGEX = Regex("""^[\d.,\s]+[kmb]?$""", RegexOption.IGNORE_CASE)
    private val DIGITS_ONLY_REGEX = Regex("""^[\d,\s.]+$""")
    private val ENGAGEMENT_COUNT_REGEX = Regex(
        """^[\d.,\s]+[kmb]?\s+(likes?|comments?|shares?|views?|plays?|reactions?|saves?)$""",
        RegexOption.IGNORE_CASE
    )
    private val TIMESTAMP_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
    // FIX 1: Strict author patterns (priority a > b > c > d)
    private val AUTHOR_PATTERN_B_REGEX = Regex("""^view\s+(.+?)['\u2019]s?\s+reels\.?$""", RegexOption.IGNORE_CASE)
    private val AUTHOR_PATTERN_C_REGEX = Regex("""^follow\s+(.+?)\.?$""", RegexOption.IGNORE_CASE)

    private data class SettledBottomLeftNode(
        val leftFrac: Float,
        val topFrac: Float,
        val rightFrac: Float,
        val bottomFrac: Float,
        val clickable: Boolean,
        val className: String,
        val viewId: String,
        val text: String,
        val contentDesc: String
    )

    private data class NavTabCandidate(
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

    private class TraversalState(
        val config: FacebookPackageConfig,
        val screenW: Int,
        val screenH: Int
    ) {
        var nodesVisited = 0
        var hasConfiguredReelId = false
        var hasFullScreenContainer = false
        var bestContainerWFrac = 0f
        var bestContainerHFrac = 0f
        var bestContainerArea = 0f
        var isSheetFrozen = false
        var freezeReason = ""
        var excludedScreenReason = ""
        var isAd = false
        var adMatchedLabel = ""
        val rawRightCandidates = ArrayList<FbRightColNode>()
        val horizontalRowTrackers = ArrayList<Pair<Float, Float>>() // (leftFrac, centerYFrac) for bottom/top bar detection
        val navTabCandidates = ArrayList<NavTabCandidate>()
        val settledBottomLeftNodes = ArrayList<SettledBottomLeftNode>()
    }

    /**
     * Lightweight root + top-level child structural signature used to skip redundant FB full-tree scans
     * when idle content events fire without structural layout changes.
     */
    fun computeQuickLayoutSignature(root: AccessibilityNodeInfo): Long {
        var hash = 17L
        val winId = try { root.windowId } catch (_: Exception) { -1 }
        val childCount = try { root.childCount } catch (_: Exception) { 0 }
        hash = hash * 31L + winId
        hash = hash * 31L + childCount
        val limit = childCount.coerceAtMost(6)
        for (i in 0 until limit) {
            val child = try { root.getChild(i) } catch (_: Exception) { null } ?: continue
            try {
                val visible = try { child.isVisibleToUser } catch (_: Exception) { false }
                val cCount = try { child.childCount } catch (_: Exception) { 0 }
                val cls = try { child.className?.toString() ?: "" } catch (_: Exception) { "" }
                val id = try { child.viewIdResourceName ?: "" } catch (_: Exception) { "" }
                hash = hash * 31L + (if (visible) 1L else 0L)
                hash = hash * 31L + cCount
                hash = hash * 31L + cls.hashCode()
                hash = hash * 31L + id.hashCode()
            } finally {
                safeRecycle(child)
            }
        }
        return hash
    }

    fun evaluate(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        packageName: String
    ): FbReelsLayoutSnapshot {
        val config = FacebookReelsConfig.configForPackage(packageName)
        if (screenW <= 0 || screenH <= 0) {
            return FbReelsLayoutSnapshot(
                packageName = packageName,
                profileName = config.profileName,
                isReelsLayout = false,
                isSheetFrozen = false,
                freezeReason = "",
                excludedScreenReason = "",
                isAd = false,
                adMatchedLabel = "",
                hasConfiguredReelId = false,
                hasFullScreenContainer = false,
                hasBottomLeftArea = false,
                rightColumn = emptyRightColumn("invalid screen dimensions"),
                identity = FbReelIdentity("", ""),
                nodesVisited = 0,
                debugReason = "invalid screen dimensions"
            )
        }

        val isPortrait = screenH >= screenW
        if (!isPortrait && config.reelViewIds.isEmpty()) {
            return FbReelsLayoutSnapshot(
                packageName = packageName,
                profileName = config.profileName,
                isReelsLayout = false,
                isSheetFrozen = false,
                freezeReason = "",
                excludedScreenReason = "",
                isAd = false,
                adMatchedLabel = "",
                hasConfiguredReelId = false,
                hasFullScreenContainer = false,
                hasBottomLeftArea = false,
                rightColumn = emptyRightColumn("landscape orientation"),
                identity = FbReelIdentity("", ""),
                nodesVisited = 0,
                debugReason = "landscape orientation (not vertical Reels)"
            )
        }

        val state = TraversalState(config = config, screenW = screenW, screenH = screenH)

        // ID-first check for configured freeze-sheet IDs (when calibrated)
        if (config.freezeSheetViewIds.isNotEmpty()) {
            for (sheetId in config.freezeSheetViewIds) {
                val found = try { root.findAccessibilityNodeInfosByViewId(sheetId) } catch (_: Exception) { null }
                try {
                    if (!found.isNullOrEmpty()) {
                        for (n in found) {
                            state.nodesVisited++
                            val visible = try { n.isVisibleToUser } catch (_: Exception) { false }
                            if (visible) {
                                state.isSheetFrozen = true
                                state.freezeReason = "configured sheet id ($sheetId)"
                                break
                            }
                        }
                    }
                } finally {
                    if (found != null) {
                        for (n in found) safeRecycle(n)
                    }
                }
                if (state.isSheetFrozen) break
            }
        }

        // ID-first check for configured Reel IDs (when calibrated)
        if (!state.isSheetFrozen && config.reelViewIds.isNotEmpty()) {
            val rect = Rect()
            for (reelId in config.reelViewIds) {
                val found = try { root.findAccessibilityNodeInfosByViewId(reelId) } catch (_: Exception) { null }
                try {
                    if (!found.isNullOrEmpty()) {
                        for (n in found) {
                            state.nodesVisited++
                            val visible = try { n.isVisibleToUser } catch (_: Exception) { false }
                            if (!visible) continue
                            n.getBoundsInScreen(rect)
                            if (rect.width() > 0 && rect.height() > 0 &&
                                rect.right > 0 && rect.bottom > 0 &&
                                rect.left < screenW && rect.top < screenH
                            ) {
                                state.hasConfiguredReelId = true
                                val clippedWFrac = (rect.right.coerceIn(0, screenW) - rect.left.coerceIn(0, screenW)).toFloat() / screenW
                                val clippedHFrac = (rect.bottom.coerceIn(0, screenH) - rect.top.coerceIn(0, screenH)).toFloat() / screenH
                                val area = clippedWFrac * clippedHFrac
                                if (area > state.bestContainerArea) {
                                    state.bestContainerArea = area
                                    state.bestContainerWFrac = clippedWFrac
                                    state.bestContainerHFrac = clippedHFrac
                                }
                                if (clippedWFrac >= OverlayPlayerConfig.MIN_PLAYER_WIDTH_FRAC &&
                                    clippedHFrac >= OverlayPlayerConfig.MIN_PLAYER_HEIGHT_FRAC
                                ) {
                                    state.hasFullScreenContainer = true
                                }
                            }
                        }
                    }
                } finally {
                    if (found != null) {
                        for (n in found) safeRecycle(n)
                    }
                }
            }
            if (!state.hasConfiguredReelId) {
                return FbReelsLayoutSnapshot(
                    packageName = packageName,
                    profileName = config.profileName,
                    isReelsLayout = false,
                    isSheetFrozen = false,
                    freezeReason = "",
                    excludedScreenReason = "",
                    isAd = false,
                    adMatchedLabel = "",
                    hasConfiguredReelId = false,
                    hasFullScreenContainer = false,
                    hasBottomLeftArea = false,
                    rightColumn = emptyRightColumn("missing configured reelViewIds"),
                    identity = FbReelIdentity("", ""),
                    nodesVisited = state.nodesVisited,
                    debugReason = "missing configured reelViewIds"
                )
            }
        }

        if (!state.isSheetFrozen) {
            traverseTreeBoundedBfs(root, state)
        }

        val rightColumn = if (!state.isSheetFrozen && state.excludedScreenReason.isEmpty()) {
            analyzeRightColumn(state.rawRightCandidates, state.horizontalRowTrackers, config)
        } else {
            emptyRightColumn("aborted on negative signal")
        }
        val hasBottomLeftArea = state.settledBottomLeftNodes.isNotEmpty()
        val selectedNonReelsTab = detectSelectedNonReelsNavTab(state.navTabCandidates)
        val isExcludedScreen = state.excludedScreenReason.isNotEmpty()

        // Portrait full-screen vertical video page + right vertical column (3+ stacked buttons) + bottom-left area
        // (OR an explicitly configured Reel view ID once calibrated from TreeDump)
        val geometryMatched = isPortrait &&
            state.hasFullScreenContainer &&
            rightColumn.matched &&
            hasBottomLeftArea

        val isReelsLayout = !state.isSheetFrozen &&
            !isExcludedScreen &&
            selectedNonReelsTab.isEmpty() &&
            (state.hasConfiguredReelId || geometryMatched)

        val identity = if (!state.isSheetFrozen && !isExcludedScreen && selectedNonReelsTab.isEmpty() && !state.isAd && hasBottomLeftArea) {
            extractSettledIdentity(state.settledBottomLeftNodes, config)
        } else {
            FbReelIdentity("", "")
        }

        val wPct = (state.bestContainerWFrac * 100f).toInt()
        val hPct = (state.bestContainerHFrac * 100f).toInt()
        val debugReason = when {
            state.isSheetFrozen -> "frozen: ${state.freezeReason}"
            isExcludedScreen -> "excluded screen: ${state.excludedScreenReason}"
            selectedNonReelsTab.isNotEmpty() -> "non-Reels tab '$selectedNonReelsTab' selected"
            !isPortrait -> "landscape orientation (not vertical Reels)"
            state.hasConfiguredReelId && rightColumn.matched ->
                "Reels matched (config ID ${wPct}%x${hPct}% + right column: ${rightColumn.detectedOrderLabel})"
            state.hasConfiguredReelId ->
                "Reels matched (config ID ${wPct}%x${hPct}%; rightCol=${rightColumn.reason})"
            geometryMatched ->
                "Reels matched (${wPct}%x${hPct}% + ${rightColumn.detectedOrderLabel}, coreRoles=${rightColumn.coreActionRoleCount}/3)"
            !state.hasFullScreenContainer -> "container too small (${wPct}%x${hPct}%)"
            !rightColumn.matched -> rightColumn.reason
            !hasBottomLeftArea -> "missing bottom-left author/caption area"
            else -> "not Reels layout"
        }

        return FbReelsLayoutSnapshot(
            packageName = packageName,
            profileName = config.profileName,
            isReelsLayout = isReelsLayout,
            isSheetFrozen = state.isSheetFrozen,
            freezeReason = state.freezeReason,
            excludedScreenReason = state.excludedScreenReason,
            isAd = state.isAd,
            adMatchedLabel = state.adMatchedLabel,
            hasConfiguredReelId = state.hasConfiguredReelId,
            hasFullScreenContainer = state.hasFullScreenContainer,
            containerWidthFrac = state.bestContainerWFrac,
            containerHeightFrac = state.bestContainerHFrac,
            selectedNonReelsTab = selectedNonReelsTab,
            hasBottomLeftArea = hasBottomLeftArea,
            rightColumn = rightColumn,
            identity = identity,
            nodesVisited = state.nodesVisited,
            debugReason = debugReason
        )
    }

    /**
     * Produces the Facebook Reels summary block for TreeDump:
     * isReelsLayout, reason, settled identity, ad/freeze flags, and right-column nodes (bottom -> top) in fractions.
     */
    fun formatDebugSummaryLines(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
        packageName: String
    ): List<String> {
        val snapshot = evaluate(root, screenW, screenH, packageName)
        val col = snapshot.rightColumn
        val lines = ArrayList<String>()

        lines.add("--- FB REELS FINGERPRINT & RIGHT COLUMN SUMMARY ---")
        lines.add(
            "fbReelsResult: isReelsLayout=${snapshot.isReelsLayout} | " +
                "profile=${snapshot.profileName} | " +
                "isSheetFrozen=${snapshot.isSheetFrozen} | " +
                "excluded=${snapshot.excludedScreenReason.ifEmpty { "none" }} | " +
                "${snapshot.overlayDebugMetrics()} | " +
                "isAd=${snapshot.isAd}(${snapshot.adMatchedLabel.ifEmpty { "none" }}) | " +
                "hasConfigReelId=${snapshot.hasConfiguredReelId} | " +
                "hasFullScreen=${snapshot.hasFullScreenContainer} | " +
                "hasBottomLeft=${snapshot.hasBottomLeftArea} | " +
                "coreRoles=${col.coreActionRoleCount}/3 | " +
                "nodesVisited=${snapshot.nodesVisited}/${FacebookReelsConfig.MAX_TRAVERSAL_NODES}"
        )
        lines.add("fbReelsReason: ${snapshot.debugReason}")
        lines.add(
            "fbSettledIdentity: key=${snapshot.identity.normalizedKey()} | " +
                "author=${snapshot.identity.author.ifEmpty { "NONE" }} | " +
                "authorPattern=${snapshot.identity.authorPattern} | " +
                "authorTopFrac=${snapshot.identity.formatTopFrac()} | " +
                "caption=${snapshot.identity.captionStatusLabel()}"
        )
        lines.add(
            String.format(
                Locale.US,
                "fbRightColStats: rawCandidates=%d | alignedSlots=%d | medianCenterX=%.3f | xSpread=%.3f | verticalSpan=%.3f | coreRoles=%d/3 | keywordConfirm=%d | order=%s",
                col.rawCandidateCount,
                col.alignedNodesBottomToTop.size,
                col.medianCenterXFrac,
                col.xSpreadFrac,
                col.verticalSpanFrac,
                col.coreActionRoleCount,
                col.keywordConfirmCount,
                col.detectedOrderLabel
            )
        )

        if (col.alignedNodesBottomToTop.isEmpty()) {
            lines.add("fbRightColNodes (bottom -> top): NONE")
        } else {
            lines.add("fbRightColNodes (bottom -> top, screen fractions):")
            col.alignedNodesBottomToTop.forEachIndexed { idx, assigned ->
                val n = assigned.node
                lines.add(
                    String.format(
                        Locale.US,
                        "  [%d] role=%s (kwConfirm=%s) | left=%.3f top=%.3f right=%.3f bottom=%.3f | cx=%.3f cy=%.3f w=%.3f h=%.3f | id=%s | class=%s | text=%s | desc=%s",
                        idx,
                        assigned.role.displayName,
                        assigned.confirmedByKeyword,
                        n.leftFrac,
                        n.topFrac,
                        n.rightFrac,
                        n.bottomFrac,
                        n.centerXFrac,
                        n.centerYFrac,
                        n.widthFrac,
                        n.heightFrac,
                        n.viewId.ifEmpty { "null" },
                        n.className.ifEmpty { "null" },
                        n.text.replace("\n", "\\n").ifEmpty { "null" },
                        n.contentDesc.replace("\n", "\\n").ifEmpty { "null" }
                    )
                )
            }
        }

        if (col.rejectedRightNodes.isNotEmpty()) {
            lines.add("fbRightColFilteredOut (clickable nodes with x > 0.80 not in aligned column):")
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
        lines.add("--- END FB REELS SUMMARY ---")
        return lines
    }

    private fun traverseTreeBoundedBfs(root: AccessibilityNodeInfo, state: TraversalState) {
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
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        val w = rect.width()
                        val h = rect.height()
                        val onScreenPartial = w > 0 && h > 0 &&
                            rect.right > 0 && rect.bottom > 0 &&
                            rect.left < state.screenW && rect.top < state.screenH

                        if (onScreenPartial) {
                            val leftFrac = rect.left.toFloat() / state.screenW
                            val topFrac = rect.top.toFloat() / state.screenH
                            val rightFrac = rect.right.toFloat() / state.screenW
                            val bottomFrac = rect.bottom.toFloat() / state.screenH
                            val widthFrac = w.toFloat() / state.screenW
                            val heightFrac = h.toFloat() / state.screenH
                            val centerXFrac = (leftFrac + rightFrac) * 0.5f
                            val centerYFrac = (topFrac + bottomFrac) * 0.5f

                            val completelyOnScreen = rect.left >= 0 && rect.top >= 0 &&
                                rect.right <= state.screenW && rect.bottom <= state.screenH

                            val clickable = try { node.isClickable } catch (_: Exception) { false }
                            val selected = try { node.isSelected } catch (_: Exception) { false }
                            val editable = try { node.isEditable } catch (_: Exception) { false }
                            val text = try { node.text?.toString()?.trim() ?: "" } catch (_: Exception) { "" }
                            val desc = try { node.contentDescription?.toString()?.trim() ?: "" } catch (_: Exception) { "" }

                            if (viewId.isNotEmpty() && viewId in state.config.reelViewIds) {
                                state.hasConfiguredReelId = true
                            }

                            // Early stop on comment/share bottom sheet freeze
                            val freezeHit = detectOverlaySheetFreeze(
                                cls = cls,
                                viewId = viewId,
                                editable = editable,
                                text = text,
                                desc = desc,
                                topFrac = topFrac,
                                heightFrac = heightFrac,
                                widthFrac = widthFrac,
                                config = state.config
                            )
                            if (freezeHit != null) {
                                state.isSheetFrozen = true
                                state.freezeReason = freezeHit
                                break
                            }

                            // Early stop on excluded non-Reels screens (Notifications, Search, Profile, Feed, Watch, Stories)
                            if (completelyOnScreen) {
                                val excludedHit = detectExcludedNonReelsScreen(
                                    text = text,
                                    desc = desc,
                                    topFrac = topFrac,
                                    leftFrac = leftFrac
                                )
                                if (excludedHit != null) {
                                    state.excludedScreenReason = excludedHit
                                    break
                                }
                            }

                            // Full-screen vertical container check using clipped bounds against screen
                            val clippedWFrac = (rect.right.coerceIn(0, state.screenW) - rect.left.coerceIn(0, state.screenW)).toFloat() / state.screenW
                            val clippedHFrac = (rect.bottom.coerceIn(0, state.screenH) - rect.top.coerceIn(0, state.screenH)).toFloat() / state.screenH
                            val clippedArea = clippedWFrac * clippedHFrac
                            if (clippedArea > state.bestContainerArea) {
                                state.bestContainerArea = clippedArea
                                state.bestContainerWFrac = clippedWFrac
                                state.bestContainerHFrac = clippedHFrac
                            }
                            if (clippedWFrac >= OverlayPlayerConfig.MIN_PLAYER_WIDTH_FRAC &&
                                clippedHFrac >= OverlayPlayerConfig.MIN_PLAYER_HEIGHT_FRAC
                            ) {
                                state.hasFullScreenContainer = true
                            }

                            // Exact match ad check ("Sponsored" or "Ad" ONLY, never substring)
                            if (!state.isAd && completelyOnScreen && leftFrac < 0.70f && topFrac >= 0.55f && bottomFrac <= 0.98f) {
                                val exactAd = matchExactAdLabel(text, desc)
                                if (exactAd != null) {
                                    state.isAd = true
                                    state.adMatchedLabel = exactAd
                                }
                            }

                            // Track horizontal bar clickable items (bottom/top nav & horizontal post action row)
                            if (clickable && completelyOnScreen) {
                                state.horizontalRowTrackers.add(Pair(leftFrac, centerYFrac))
                            }
                            if (completelyOnScreen && (topFrac < 0.18f || topFrac >= 0.86f)) {
                                val navLabel = desc.ifEmpty { text }
                                if ((clickable || selected) && navLabel.isNotEmpty()) {
                                    state.navTabCandidates.add(
                                        NavTabCandidate(
                                            leftFrac = leftFrac,
                                            centerYFrac = centerYFrac,
                                            isSelected = selected,
                                            label = navLabel
                                        )
                                    )
                                }
                            }

                            // Right-side clickable buttons (x > 0.80 * screenWidth), completely on-screen
                            if (clickable && completelyOnScreen && leftFrac > state.config.rightColMinX) {
                                state.rawRightCandidates.add(
                                    FbRightColNode(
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
                                        text = text,
                                        contentDesc = desc
                                    )
                                )
                            }

                            // Settled bottom-left zone ONLY (visible=true, completely on screen, leftFrac < 0.60, topFrac in 0.65..0.99)
                            if (completelyOnScreen &&
                                leftFrac < state.config.bottomLeftMaxLeftFrac &&
                                topFrac >= state.config.bottomLeftMinTopFrac &&
                                topFrac <= state.config.bottomLeftMaxTopFrac &&
                                (text.isNotEmpty() || desc.isNotEmpty())
                            ) {
                                state.settledBottomLeftNodes.add(
                                    SettledBottomLeftNode(
                                        leftFrac = leftFrac,
                                        topFrac = topFrac,
                                        rightFrac = rightFrac,
                                        bottomFrac = bottomFrac,
                                        clickable = clickable,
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

    private fun detectSelectedNonReelsNavTab(candidates: List<NavTabCandidate>): String {
        if (candidates.size < FacebookReelsConfig.HORIZONTAL_BAR_MIN_ITEMS) return ""
        for (tab in candidates) {
            if (!tab.isSelected) continue
            val lower = tab.label.trim().lowercase(Locale.US)
            if (lower.isEmpty() || lower.contains("reels")) continue
            val isKnownNonReelsTab = lower == "home" ||
                lower == "watch" ||
                lower == "video" ||
                lower == "friends" ||
                lower == "marketplace" ||
                lower == "notifications" ||
                lower == "menu" ||
                lower == "groups" ||
                lower == "feeds" ||
                lower == "profile" ||
                lower.startsWith("home,") ||
                lower.startsWith("watch,") ||
                lower.startsWith("video,") ||
                lower.startsWith("friends,") ||
                lower.startsWith("marketplace,") ||
                lower.startsWith("notifications,") ||
                lower.startsWith("menu,") ||
                lower.startsWith("groups,") ||
                lower.startsWith("feeds,") ||
                lower.startsWith("profile,")
            if (!isKnownNonReelsTab) continue

            val sameRowSlots = ArrayList<Float>()
            for (other in candidates) {
                if (abs(other.centerYFrac - tab.centerYFrac) <= FacebookReelsConfig.HORIZONTAL_BAR_Y_TOLERANCE) {
                    if (sameRowSlots.none { existing -> abs(existing - other.leftFrac) < 0.08f }) {
                        sameRowSlots.add(other.leftFrac)
                    }
                }
            }
            if (sameRowSlots.size >= FacebookReelsConfig.HORIZONTAL_BAR_MIN_ITEMS &&
                sameRowSlots.any { it < 0.45f } &&
                sameRowSlots.any { it > 0.55f }
            ) {
                return lower
            }
        }
        return ""
    }

    private fun detectOverlaySheetFreeze(
        cls: String,
        viewId: String,
        editable: Boolean,
        text: String,
        desc: String,
        topFrac: Float,
        heightFrac: Float,
        widthFrac: Float,
        config: FacebookPackageConfig
    ): String? {
        if (editable || cls.contains("EditText", ignoreCase = true)) {
            return "visible EditText (comments/share input)"
        }
        if (viewId.isNotEmpty() && viewId in config.freezeSheetViewIds) {
            return "configured sheet id ($viewId)"
        }
        val lowerId = viewId.lowercase(Locale.US)
        if (lowerId.contains("bottom_sheet") ||
            lowerId.contains("comment_composer") ||
            lowerId.contains("share_sheet") ||
            lowerId.contains("sharesheet")
        ) {
            return "sheet viewId ($viewId)"
        }
        // Modal bottom-sheet header / comment composer hints (when occupying modal sheet area)
        val lowerText = text.lowercase(Locale.US)
        val lowerDesc = desc.lowercase(Locale.US)
        if (lowerText.startsWith("write a comment") ||
            lowerText.startsWith("add a comment") ||
            lowerText.startsWith("comment as ") ||
            lowerDesc.startsWith("write a comment") ||
            lowerDesc.startsWith("add a comment") ||
            lowerDesc.startsWith("comment as ")
        ) {
            return "comment composer visible"
        }
        if (cls.contains("BottomSheet", ignoreCase = true) && widthFrac >= 0.80f && heightFrac >= 0.30f && topFrac >= 0.10f) {
            return "BottomSheet visible"
        }
        return null
    }

    /**
     * Immediately exclude Notifications, Search, Profile, Home Feed, Watch, and Stories screens.
     */
    private fun detectExcludedNonReelsScreen(
        text: String,
        desc: String,
        topFrac: Float,
        leftFrac: Float
    ): String? {
        val lowerText = text.trim().lowercase(Locale.US)
        val lowerDesc = desc.trim().lowercase(Locale.US)

        // Home feed / Watch / Stories markers
        if (lowerText == "what's on your mind?" ||
            lowerDesc == "what's on your mind?" ||
            lowerText.contains("what's on your mind") ||
            lowerDesc.contains("what's on your mind") ||
            lowerText == "create story" ||
            lowerDesc == "create story" ||
            lowerText == "create a post" ||
            lowerDesc == "create a post" ||
            lowerText == "write something here..." ||
            lowerDesc == "write something here..." ||
            lowerText.startsWith("write something") ||
            lowerDesc.startsWith("write something") ||
            lowerText == "reels and short videos" ||
            lowerDesc == "reels and short videos"
        ) {
            return "feed/watch/stories screen"
        }

        // Notifications screen markers
        if (lowerText == "see previous notifications" ||
            lowerDesc == "see previous notifications" ||
            lowerText.contains("see previous notifications") ||
            lowerDesc.contains("see previous notifications") ||
            (topFrac < 0.16f && leftFrac < 0.45f && (lowerText == "notifications" || lowerDesc == "notifications"))
        ) {
            return "notifications screen"
        }

        // Search screen markers
        if (lowerText == "recent searches" ||
            lowerDesc == "recent searches" ||
            (topFrac < 0.16f && (lowerText == "search facebook" || lowerDesc == "search facebook"))
        ) {
            return "search screen"
        }

        // Profile screen markers
        if (lowerText == "edit profile" ||
            lowerDesc == "edit profile" ||
            lowerText == "add to story" ||
            lowerDesc == "add to story" ||
            lowerText == "see your about info" ||
            lowerDesc == "see your about info" ||
            lowerText == "manage posts" ||
            lowerDesc == "manage posts"
        ) {
            return "profile screen"
        }

        return null
    }

    /**
     * Requirement 5: EXACT match only ("Sponsored" or "Ad"), never substring match.
     */
    private fun matchExactAdLabel(text: String, desc: String): String? {
        val cleanText = text.trim()
        if (cleanText.equals("Sponsored", ignoreCase = true) || cleanText.equals("Ad", ignoreCase = true)) {
            return cleanText
        }
        val cleanDesc = desc.trim()
        if (cleanDesc.equals("Sponsored", ignoreCase = true) || cleanDesc.equals("Ad", ignoreCase = true)) {
            return cleanDesc
        }
        return null
    }

    // =========================================================================
    // REQUIREMENT 1: RIGHT-SIDE VERTICAL ACTION COLUMN (GEOMETRY PRIMARY)
    // =========================================================================

    private fun analyzeRightColumn(
        rawCandidates: List<FbRightColNode>,
        horizontalRowTrackers: List<Pair<Float, Float>>,
        config: FacebookPackageConfig
    ): FbRightColumnAnalysis {
        if (rawCandidates.isEmpty()) {
            return emptyRightColumn("no clickable nodes at x > 0.80")
        }

        val rejected = ArrayList<Pair<FbRightColNode, String>>()
        val inVerticalBand = ArrayList<FbRightColNode>()

        for (node in rawCandidates) {
            val isHorizontalRowItem = isPartOfHorizontalRow(node, horizontalRowTrackers)
            when {
                isHorizontalRowItem -> rejected.add(Pair(node, "part of horizontal row (nav/feed action bar)"))
                node.topFrac < config.rightColMinY -> rejected.add(Pair(node, "above column top (y < ${config.rightColMinY})"))
                node.bottomFrac > config.rightColMaxY -> rejected.add(Pair(node, "below column bottom (y > ${config.rightColMaxY})"))
                node.widthFrac > config.rightColMaxBtnWidthFrac -> rejected.add(Pair(node, "too wide"))
                node.heightFrac > config.rightColMaxBtnHeightFrac -> rejected.add(Pair(node, "too tall"))
                else -> inVerticalBand.add(node)
            }
        }

        if (inVerticalBand.size < config.rightColMinButtons) {
            return FbRightColumnAnalysis(
                matched = false,
                rawCandidateCount = rawCandidates.size,
                alignedNodesBottomToTop = emptyList(),
                rejectedRightNodes = rejected,
                medianCenterXFrac = 0f,
                xSpreadFrac = 0f,
                verticalSpanFrac = 0f,
                keywordConfirmCount = 0,
                coreActionRoleCount = 0,
                detectedOrderLabel = "NONE",
                reason = "too few right-column candidates (${inVerticalBand.size} < ${config.rightColMinButtons})"
            )
        }

        val deduped = deduplicateByVerticalPosition(inVerticalBand, config)
        val sortedXs = deduped.map { it.centerXFrac }.sorted()
        val medianX = sortedXs[sortedXs.size / 2]

        val xAligned = ArrayList<FbRightColNode>()
        for (node in deduped) {
            if (abs(node.centerXFrac - medianX) <= config.rightColMaxXSpreadFrac) {
                xAligned.add(node)
            } else {
                rejected.add(Pair(node, "x misaligned from median"))
            }
        }

        // Sort BOTTOM -> TOP and extract the tightest contiguous vertical button column
        xAligned.sortByDescending { it.centerYFrac }
        val aligned = selectTightestVerticalCluster(xAligned, rejected, config)

        if (aligned.size < config.rightColMinButtons) {
            return FbRightColumnAnalysis(
                matched = false,
                rawCandidateCount = rawCandidates.size,
                alignedNodesBottomToTop = emptyList(),
                rejectedRightNodes = rejected,
                medianCenterXFrac = medianX,
                xSpreadFrac = 0f,
                verticalSpanFrac = 0f,
                keywordConfirmCount = 0,
                coreActionRoleCount = 0,
                detectedOrderLabel = "NONE",
                reason = "too few tightly stacked x-aligned right buttons (${aligned.size} < ${config.rightColMinButtons})"
            )
        }

        val minX = aligned.minOf { it.centerXFrac }
        val maxX = aligned.maxOf { it.centerXFrac }
        val xSpread = maxX - minX
        val verticalSpan = aligned.first().centerYFrac - aligned.last().centerYFrac

        // Language-independent guard against repeated feed-card 3-dot overflow buttons
        val nonEmptyDescs = aligned.map { it.contentDesc.lowercase(Locale.US) }.filter { it.isNotEmpty() }
        val allIdenticalDesc = nonEmptyDescs.size >= config.rightColMinButtons && nonEmptyDescs.distinct().size == 1
        val nonEmptyIds = aligned.map { it.viewId }.filter { it.isNotEmpty() }
        val allIdenticalId = nonEmptyIds.size >= config.rightColMinButtons && nonEmptyIds.distinct().size == 1

        // Assign roles bottom -> top
        val assigned = aligned.map { node ->
            val kwRole = detectOptionalKeywordRole(node)
            FbAssignedRightColNode(
                node = node,
                role = kwRole ?: FbRightColumnRole.ACTION,
                confirmedByKeyword = kwRole != null
            )
        }
        val keywordConfirmCount = assigned.count { it.confirmedByKeyword }
        val coreActionRoleCount = assigned
            .map { it.role }
            .filter {
                it == FbRightColumnRole.LIKE ||
                    it == FbRightColumnRole.COMMENT ||
                    it == FbRightColumnRole.SHARE
            }
            .distinct()
            .size
        val detectedOrderLabel = assigned.joinToString(" -> ") { item ->
            if (item.confirmedByKeyword) "${item.role.displayName}*" else item.role.displayName
        }

        val spanValid = verticalSpan >= config.rightColMinVerticalSpanFrac
        val notRepeatedMenus = !allIdenticalDesc && !allIdenticalId
        val matched = notRepeatedMenus && spanValid

        val reason = when {
            !notRepeatedMenus -> "rejected: repeated identical right-edge feed buttons"
            !spanValid -> String.format(Locale.US, "right-column vertical span too small (%.3f < %.2f)", verticalSpan, config.rightColMinVerticalSpanFrac)
            else -> "right-side vertical column matched (${aligned.size} buttons, coreRoles=$coreActionRoleCount/3, $detectedOrderLabel)"
        }

        return FbRightColumnAnalysis(
            matched = matched,
            rawCandidateCount = rawCandidates.size,
            alignedNodesBottomToTop = assigned,
            rejectedRightNodes = rejected,
            medianCenterXFrac = medianX,
            xSpreadFrac = xSpread,
            verticalSpanFrac = verticalSpan,
            keywordConfirmCount = keywordConfirmCount,
            coreActionRoleCount = coreActionRoleCount,
            detectedOrderLabel = detectedOrderLabel,
            reason = reason
        )
    }

    /**
     * Rejects buttons that belong to a horizontal row (such as Facebook Feed's horizontal
     * Like / Comment / Share bar below a post, Watch video horizontal action bar, or nav bar).
     */
    private fun isPartOfHorizontalRow(
        node: FbRightColNode,
        horizontalRowTrackers: List<Pair<Float, Float>>
    ): Boolean {
        val distinctLeftSlots = ArrayList<Float>()
        for ((leftFrac, cy) in horizontalRowTrackers) {
            if (abs(cy - node.centerYFrac) <= FacebookReelsConfig.HORIZONTAL_BAR_Y_TOLERANCE) {
                val isNewSlot = distinctLeftSlots.none { existing -> abs(existing - leftFrac) < 0.12f }
                if (isNewSlot) {
                    distinctLeftSlots.add(leftFrac)
                }
            }
        }
        // A Reels right-side button has at most 1 clickable item on the left (e.g., author/follow),
        // whereas a horizontal post action bar / nav bar has 3+ clickable items spread across left & middle!
        return distinctLeftSlots.size >= FacebookReelsConfig.HORIZONTAL_BAR_MIN_ITEMS &&
            distinctLeftSlots.any { it < 0.25f } &&
            distinctLeftSlots.any { it in 0.25f..0.68f }
    }

    private fun deduplicateByVerticalPosition(
        candidates: List<FbRightColNode>,
        config: FacebookPackageConfig
    ): List<FbRightColNode> {
        val sorted = candidates.sortedByDescending { it.centerYFrac }
        val result = ArrayList<FbRightColNode>()
        for (candidate in sorted) {
            val existingIdx = result.indexOfFirst { existing ->
                abs(existing.centerYFrac - candidate.centerYFrac) < config.rightColMinYGapFrac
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

    private fun nodeInformativenessScore(node: FbRightColNode): Int {
        var score = 0
        if (detectOptionalKeywordRole(node) != null) score += 8
        if (node.contentDesc.isNotEmpty()) score += 4
        if (node.viewId.isNotEmpty()) score += 2
        if (node.widthFrac <= 0.16f && node.heightFrac <= 0.10f) score += 1
        return score
    }

    private fun selectTightestVerticalCluster(
        sortedBottomToTop: List<FbRightColNode>,
        rejected: MutableList<Pair<FbRightColNode, String>>,
        config: FacebookPackageConfig
    ): List<FbRightColNode> {
        if (sortedBottomToTop.isEmpty()) return emptyList()

        val clusters = ArrayList<MutableList<FbRightColNode>>()
        var current = ArrayList<FbRightColNode>()
        current.add(sortedBottomToTop[0])
        clusters.add(current)

        for (i in 1 until sortedBottomToTop.size) {
            val prev = sortedBottomToTop[i - 1]
            val curr = sortedBottomToTop[i]
            val gap = prev.centerYFrac - curr.centerYFrac
            if (gap <= config.rightColMaxAdjacentYGapFrac) {
                current.add(curr)
            } else {
                current = ArrayList()
                current.add(curr)
                clusters.add(current)
            }
        }

        val bestCluster = clusters.maxWithOrNull(
            compareBy<List<FbRightColNode>> { it.size }
                .thenBy { it.first().centerYFrac }
        ) ?: emptyList()

        if (clusters.size > 1) {
            for (cluster in clusters) {
                if (cluster !== bestCluster) {
                    for (node in cluster) {
                        rejected.add(
                            Pair(node, "outside tight vertical cluster (gap > ${config.rightColMaxAdjacentYGapFrac})")
                        )
                    }
                }
            }
        }
        return bestCluster
    }

    /**
     * Right-column button role detection (Like, Comment, Share, Save, More, Audio).
     */
    private fun detectOptionalKeywordRole(node: FbRightColNode): FbRightColumnRole? {
        val desc = node.contentDesc.lowercase(Locale.US)
        val text = node.text.lowercase(Locale.US)
        val id = node.viewId.lowercase(Locale.US)

        return when {
            desc.contains("like") || text == "like" || id.contains("like") -> FbRightColumnRole.LIKE
            desc.contains("comment") || text == "comment" || id.contains("comment") -> FbRightColumnRole.COMMENT
            desc.contains("share") || desc.contains("send") || text == "share" || id.contains("share") -> FbRightColumnRole.SHARE
            desc.contains("save") || desc.contains("bookmark") || text == "save" || id.contains("save") -> FbRightColumnRole.SAVE
            desc.contains("more") || desc.contains("menu") || desc.contains("options") || id.contains("more") -> FbRightColumnRole.MORE
            desc.contains("audio") || desc.contains("sound") || desc.contains("music") || id.contains("audio") -> FbRightColumnRole.AUDIO
            else -> null
        }
    }

    // =========================================================================
    // FIX 1 & FIX 2: STRICT AUTHOR PARSING (a > b > c > d) & CAPTION EXTRACTION
    // =========================================================================

    private data class AuthorMatch(
        val pattern: String, // "a", "b", "c", "d"
        val normalizedAuthor: String,
        val topFrac: Float
    )

    private fun extractSettledIdentity(
        nodes: List<SettledBottomLeftNode>,
        config: FacebookPackageConfig
    ): FbReelIdentity {
        if (nodes.isEmpty()) {
            return FbReelIdentity(
                author = "",
                captionPart = "",
                authorPattern = "none",
                authorTopFrac = null,
                captionDroppedReason = "no_valid_author"
            )
        }

        // FIX 1: Author parsing ONLY from patterns a > b > c > d within visible=true,
        // leftFrac < 0.60, topFrac 0.80..0.97
        var matchA: AuthorMatch? = null
        var matchB: AuthorMatch? = null
        var matchC: AuthorMatch? = null
        var matchD: AuthorMatch? = null

        for (node in nodes) {
            if (node.leftFrac >= config.authorMaxLeftFrac) continue
            if (node.topFrac < config.authorMinTopFrac || node.topFrac > config.authorMaxTopFrac) continue

            val desc = node.contentDesc.trim()
            val text = node.text.trim()

            // Primary source is contentDescription (desc); fallback to text only if desc is empty
            val primaryLabel = desc.ifEmpty { text }
            if (primaryLabel.isEmpty()) continue

            if (matchA == null) {
                parseAuthorPatternA(primaryLabel)?.let { name ->
                    matchA = AuthorMatch("a", name, node.topFrac)
                }
            }
            if (matchB == null) {
                parseAuthorPatternB(primaryLabel)?.let { name ->
                    matchB = AuthorMatch("b", name, node.topFrac)
                }
            }
            if (matchC == null) {
                parseAuthorPatternC(primaryLabel)?.let { name ->
                    matchC = AuthorMatch("c", name, node.topFrac)
                }
            }
            if (matchD == null) {
                val musicSource = if (desc.contains(" · ") || desc.contains("\u00B7")) desc else text
                parseAuthorPatternD(musicSource)?.let { name ->
                    matchD = AuthorMatch("d", name, node.topFrac)
                }
            }
        }

        // Priority: a > b > c > d (all normalized with lowercase + trim for consistent comparison)
        val chosenAuthor = matchA ?: matchB ?: matchC ?: matchD
        if (chosenAuthor == null) {
            return FbReelIdentity(
                author = "",
                captionPart = "",
                authorPattern = "none",
                authorTopFrac = null,
                captionDroppedReason = "no_valid_author"
            )
        }

        // FIX 2: Caption = longest clickable text in bottom-left (leftFrac < 0.15, topFrac > 0.90)
        // that does NOT match any author pattern (a/b/c/d). First ~40 chars; empty if none found.
        var bestCaption = ""
        var lastDropReason: String? = null

        for (node in nodes) {
            if (!node.clickable) continue
            if (node.leftFrac >= config.captionMaxLeftFrac) continue
            if (node.topFrac <= config.captionMinTopFrac) continue

            val desc = node.contentDesc.trim()
            val text = node.text.trim()
            if (matchesAnyAuthorPattern(desc) || matchesAnyAuthorPattern(text)) {
                lastDropReason = "author_pattern_node"
                continue
            }

            val rawCandidate = text.ifEmpty { desc }
            if (rawCandidate.isEmpty()) continue

            if (isBlockedAuthorOrUiText(rawCandidate)) {
                lastDropReason = "blocked_ui_label"
                continue
            }
            val drop = labelDropReason(rawCandidate)
            if (drop != null) {
                lastDropReason = drop
                continue
            }

            val cleaned = cleanCaptionPrefix(rawCandidate)
            if (cleaned.isEmpty()) {
                lastDropReason = "empty_after_clean"
                continue
            }
            if (isBlockedAuthorOrUiText(cleaned)) {
                lastDropReason = "blocked_ui_label"
                continue
            }
            val cleanedDrop = labelDropReason(cleaned)
            if (cleanedDrop != null) {
                lastDropReason = cleanedDrop
                continue
            }
            if (cleaned == chosenAuthor.normalizedAuthor) {
                lastDropReason = "same_as_author"
                continue
            }

            if (cleaned.length > bestCaption.length) {
                bestCaption = cleaned
            }
        }

        val captionPrefix = bestCaption.take(FacebookReelsConfig.CAPTION_PREFIX_LENGTH).trim()
        return FbReelIdentity(
            author = chosenAuthor.normalizedAuthor,
            captionPart = captionPrefix,
            authorPattern = chosenAuthor.pattern,
            authorTopFrac = chosenAuthor.topFrac,
            captionDroppedReason = if (captionPrefix.isEmpty()) (lastDropReason ?: "none") else null
        )
    }

    /**
     * Pattern a: desc = "<NAME>, Privacy setting <...>. View profile" -> NAME before ", Privacy setting"
     */
    private fun parseAuthorPatternA(raw: String): String? {
        if (raw.isEmpty()) return null
        val lower = raw.lowercase(Locale.US)
        val idx = lower.indexOf(", privacy setting")
        if (idx <= 0 || !lower.contains("view profile")) return null
        return sanitizeValidatedAuthorName(raw.substring(0, idx), raw)
    }

    /**
     * Pattern b: desc = "View <NAME>'s reels" -> NAME in the middle
     */
    private fun parseAuthorPatternB(raw: String): String? {
        if (raw.isEmpty()) return null
        val match = AUTHOR_PATTERN_B_REGEX.matchEntire(raw.trim()) ?: return null
        return sanitizeValidatedAuthorName(match.groupValues[1], raw)
    }

    /**
     * Pattern c: desc = "Follow <NAME>" -> NAME
     */
    private fun parseAuthorPatternC(raw: String): String? {
        if (raw.isEmpty()) return null
        val match = AUTHOR_PATTERN_C_REGEX.matchEntire(raw.trim()) ?: return null
        return sanitizeValidatedAuthorName(match.groupValues[1], raw)
    }

    /**
     * Pattern d (last fallback): desc = "<NAME> · Original audio" (or " · " music ticker)
     */
    private fun parseAuthorPatternD(raw: String): String? {
        if (raw.isEmpty()) return null
        val sepIdx = when {
            raw.contains(" · ") -> raw.indexOf(" · ")
            raw.contains("\u00B7") -> raw.indexOf('\u00B7')
            else -> -1
        }
        if (sepIdx <= 0) return null
        return sanitizeValidatedAuthorName(raw.substring(0, sepIdx), raw)
    }

    private fun matchesAnyAuthorPattern(raw: String): Boolean {
        if (raw.isEmpty()) return false
        val lower = raw.lowercase(Locale.US)
        if (lower.indexOf(", privacy setting") > 0 && lower.contains("view profile")) return true
        if (AUTHOR_PATTERN_B_REGEX.matches(raw.trim())) return true
        if (AUTHOR_PATTERN_C_REGEX.matches(raw.trim())) return true
        if (raw.contains(" · ") || raw.contains("\u00B7")) return true
        return false
    }

    private fun sanitizeValidatedAuthorName(extracted: String, fullRaw: String): String? {
        val normalized = normalizeBasicText(extracted)
        if (normalized.length < 2) return null
        if (isBlockedAuthorOrUiText(normalized)) return null
        if (isBlockedAuthorRawContext(fullRaw)) return null
        return normalized.take(50).trim().takeIf { it.isNotEmpty() }
    }

    /**
     * FIX 1: Strict author blocklist — never accept these strings as author candidates.
     */
    private fun isBlockedAuthorOrUiText(value: String): Boolean {
        val lower = value.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return true
        if (lower == "enter fullscreen landscape mode" ||
            lower.contains("enter fullscreen landscape mode") ||
            lower == "see previous notifications" ||
            lower.contains("see previous notifications")
        ) {
            return true
        }
        if (lower.contains("reactions") ||
            lower.contains("comments") ||
            lower.contains("shares") ||
            lower.contains("saves")
        ) {
            return true
        }
        if (DIGITS_ONLY_REGEX.matches(lower) || PURE_NUMBER_REGEX.matches(lower) || TIMESTAMP_REGEX.matches(lower)) {
            return true
        }
        if (lower == "more options" ||
            lower == "share" ||
            lower == "save" ||
            lower == "like button" ||
            lower == "like" ||
            lower == "comment" ||
            lower == "follow" ||
            lower == "following" ||
            lower == "sponsored" ||
            lower == "ad" ||
            lower == "see more" ||
            lower == "see less" ||
            lower == "original audio" ||
            lower == "original sound"
        ) {
            return true
        }
        return false
    }

    private fun isBlockedAuthorRawContext(fullRaw: String): Boolean {
        val lower = fullRaw.trim().lowercase(Locale.US)
        return lower.contains("enter fullscreen landscape mode") ||
            lower.contains("see previous notifications") ||
            lower.contains("reactions") ||
            lower.contains("comments") ||
            lower.contains("shares") ||
            lower.contains("saves") ||
            lower == "more options" ||
            lower == "like button"
    }

    private fun normalizeBasicText(raw: String): String {
        return WHITESPACE_REGEX.replace(raw.trim(), " ").lowercase(Locale.US)
    }

    private fun cleanCaptionPrefix(raw: String): String {
        val withoutHashtags = HASHTAG_REGEX.replace(raw, " ")
        val strippedMore = WHITESPACE_REGEX.replace(withoutHashtags, " ")
            .trim()
            .removeSuffix("... see more")
            .removeSuffix("… see more")
            .removeSuffix(" see more")
            .removeSuffix(" see less")
            .trim()
        if (strippedMore.isEmpty()) return ""
        if (PURE_NUMBER_REGEX.matches(strippedMore) || TIMESTAMP_REGEX.matches(strippedMore)) return ""
        return strippedMore.lowercase(Locale.US)
    }

    private fun labelDropReason(raw: String): String? {
        val clean = raw.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return "empty"
        if (clean.contains("minute") && clean.contains("second")) return "seekbar_time"
        if (raw.contains(" · ") || raw.contains("\u00B7") ||
            clean.contains("original audio") || clean.contains("original sound")
        ) {
            return "music_ticker"
        }
        if (PURE_NUMBER_REGEX.matches(clean) || ENGAGEMENT_COUNT_REGEX.matches(clean) || TIMESTAMP_REGEX.matches(clean)) {
            return "numeric"
        }
        if (clean == "follow" ||
            clean == "following" ||
            clean == "requested" ||
            clean == "sponsored" ||
            clean == "ad" ||
            clean == "see more" ||
            clean == "see less" ||
            clean == "… see more" ||
            clean == "... see more" ||
            clean == "more" ||
            clean == "more options" ||
            clean == "less" ||
            clean == "like" ||
            clean == "like button" ||
            clean == "comment" ||
            clean == "share" ||
            clean == "save" ||
            clean == "send" ||
            clean == "reels"
        ) {
            return "ignored_ui_label"
        }
        if (clean.startsWith("follow ")) return "follow_button"
        return null
    }

    private fun emptyRightColumn(reason: String): FbRightColumnAnalysis {
        return FbRightColumnAnalysis(
            matched = false,
            rawCandidateCount = 0,
            alignedNodesBottomToTop = emptyList(),
            rejectedRightNodes = emptyList(),
            medianCenterXFrac = 0f,
            xSpreadFrac = 0f,
            verticalSpanFrac = 0f,
            keywordConfirmCount = 0,
            coreActionRoleCount = 0,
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
