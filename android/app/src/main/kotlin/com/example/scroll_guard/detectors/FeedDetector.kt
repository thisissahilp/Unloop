package com.example.scroll_guard.detectors

import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

class FeedDetector {

    data class DetectionResult(
        val isShortFeed: Boolean,
        val shouldEvaluateBudget: Boolean,
        val isDmInitialReel: Boolean,
        val isDmSwipeOut: Boolean
    )

    companion object {
        private const val TAG = "UnloopFeed"

        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_SNAPCHAT = "com.snapchat.android"

        val TRACKED_FEED_PACKAGES = setOf(
            PKG_INSTAGRAM,
            PKG_YOUTUBE,
            PKG_SNAPCHAT
        )

        private const val SCROLL_DEBOUNCE_MS = 750L
        private const val DM_CONTEXT_GRACE_MS = 4500L
        private const val MAX_BFS_NODES = 140
        private const val MIN_FULL_SCREEN_NODES = 6

        // Dedicated full-screen Reels viewer containers ONLY (excludes Home/Explore inline clips_video_container & clips_tab).
        private val IG_REEL_VIEWER_IDS = listOf(
            "clips_viewer_view_pager",
            "clips_swipe_refresh_container",
            "clips_viewer_root",
            "clips_viewer_video_layout"
        )

        private val IG_REEL_VIEWER_SUBSTRINGS = listOf(
            "clips_viewer",
            "clips_swipe"
        )

        // Instagram Stories use "reel_viewer_*" / "story_viewer_*".
        private val IG_STORY_PRIMARY_IDS = listOf(
            "reel_viewer_root",
            "reel_viewer_media_container",
            "story_viewer_root"
        )

        private val IG_DM_PRIMARY_IDS = listOf(
            "direct_thread_content_root",
            "message_list",
            "direct_inbox_recycler_view",
            "row_thread_composer_edittext"
        )

        private val IG_EXPLORE_SEARCH_IDS = listOf(
            "action_bar_search_edit_text",
            "search_edit_text",
            "explore_grid_recycler_view",
            "search_results_list"
        )

        // Excludes reel_recycler which appears as a horizontal Shorts shelf on YouTube Home.
        private val YT_SHORTS_PRIMARY_IDS = listOf(
            "reel_watch_player",
            "reel_player_page_container",
            "shorts_player_container",
            "reel_player_underlay"
        )

        // Excludes generic "opera_" used by Snapchat Stories; matches Spotlight only.
        private val SNAPCHAT_SPOTLIGHT_IDS = listOf(
            "spotlight",
            "spotlight_feed",
            "spotlight_player",
            "spotlight_tab"
        )
    }

    private var lastDmContextMs: Long = 0L
    private var inInstagramReels: Boolean = false
    private var inDmReelException: Boolean = false
    private var lastActiveFeedPkg: String? = null
    private val lastCountedScrollMs = HashMap<String, Long>()
    private val lastScrollIndex = HashMap<String, Int>()

    fun isTrackedFeedPackage(packageName: String): Boolean {
        return TRACKED_FEED_PACKAGES.contains(packageName)
    }

    fun isInActiveFeed(packageName: String): Boolean {
        return when (packageName) {
            PKG_INSTAGRAM -> inInstagramReels
            PKG_YOUTUBE, PKG_SNAPCHAT -> lastActiveFeedPkg == packageName
            else -> false
        }
    }

    fun resetPackageState(packageName: String? = null) {
        if (packageName == null || packageName == PKG_INSTAGRAM) {
            inInstagramReels = false
            inDmReelException = false
            lastScrollIndex.remove(PKG_INSTAGRAM)
        }
        if (packageName == null || packageName == lastActiveFeedPkg) {
            if (lastActiveFeedPkg != null) {
                lastScrollIndex.remove(lastActiveFeedPkg)
            }
            lastActiveFeedPkg = null
        }
    }

    fun inspect(
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo?,
        packageName: String,
        nowMs: Long = System.currentTimeMillis()
    ): DetectionResult {
        if (!isTrackedFeedPackage(packageName)) {
            return DetectionResult(false, false, false, false)
        }

        val isScrollEvent = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (isScrollEvent && (isNonFeedScrollSource(event) || isHorizontalScroll(event))) {
            return DetectionResult(
                isShortFeed = isInActiveFeed(packageName),
                shouldEvaluateBudget = false,
                isDmInitialReel = inDmReelException,
                isDmSwipeOut = false
            )
        }

        val effectiveRoot = rootNode ?: event.source
        return when (packageName) {
            PKG_INSTAGRAM -> inspectInstagram(event, effectiveRoot, isScrollEvent, nowMs)
            PKG_YOUTUBE -> inspectYouTube(event, effectiveRoot, isScrollEvent, nowMs)
            PKG_SNAPCHAT -> inspectSnapchat(event, effectiveRoot, isScrollEvent, nowMs)
            else -> DetectionResult(false, false, false, false)
        }
    }

    private fun inspectInstagram(
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo?,
        isScrollEvent: Boolean,
        nowMs: Long
    ): DetectionResult {
        // Ultra-fast path on scroll source viewId.
        val sourceId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (sourceId.isNotEmpty()) {
            if (sourceId.contains("direct_") ||
                sourceId.contains("message_list") ||
                sourceId.contains("inbox") ||
                sourceId.contains("thread_")
            ) {
                lastDmContextMs = nowMs
                if (inInstagramReels) {
                    Log.d(TAG, "Fast exit Instagram Reels -> DM ($sourceId)")
                    resetPackageState(PKG_INSTAGRAM)
                }
                return DetectionResult(false, false, false, false)
            }
            if (sourceId.contains("reel_viewer") ||
                sourceId.contains("story_viewer") ||
                sourceId.contains("explore") ||
                sourceId.contains("search") ||
                sourceId.contains("feed_recycler") ||
                sourceId.contains("main_feed")
            ) {
                if (inInstagramReels) {
                    Log.d(TAG, "Fast exit Instagram Reels -> Home/Explore/Stories ($sourceId)")
                    resetPackageState(PKG_INSTAGRAM)
                }
                return DetectionResult(false, false, false, false)
            }
            if (isScrollEvent && IG_REEL_VIEWER_SUBSTRINGS.any { sourceId.contains(it) }) {
                return handleInstagramReelsActive(
                    isScrollEvent = true,
                    event = event,
                    selectedTabMatched = false,
                    nowMs = nowMs
                )
            }
        }

        if (rootNode == null) {
            return if (inInstagramReels) {
                DetectionResult(true, false, inDmReelException, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        // Fast Binder lookups with immediate exclusions for DMs, Stories, and Explore/Search.
        val isDmContext = hasAnyViewId(rootNode, PKG_INSTAGRAM, IG_DM_PRIMARY_IDS)
        if (isDmContext) {
            lastDmContextMs = nowMs
        }
        val isStoriesUi = !isDmContext && hasAnyViewId(rootNode, PKG_INSTAGRAM, IG_STORY_PRIMARY_IDS)
        val isExploreOrSearch = !isDmContext && !isStoriesUi &&
            hasAnyViewId(rootNode, PKG_INSTAGRAM, IG_EXPLORE_SEARCH_IDS)
        val hasReelsViewerId = !isDmContext && !isStoriesUi && !isExploreOrSearch &&
            hasAnyViewId(rootNode, PKG_INSTAGRAM, IG_REEL_VIEWER_IDS)

        var selectedReelsTab = false
        var otherTabSelected = false
        var hasComposerOrSearchEditText = false
        var bfsReelsMatch = false
        var bfsExclusion = false
        var visitedNodes = 0

        if (!isDmContext && !isStoriesUi && !isExploreOrSearch) {
            val bfs = quickScanInstagram(rootNode, checkReelsMatch = !hasReelsViewerId)
            selectedReelsTab = bfs.selectedReelsTab
            otherTabSelected = bfs.otherTabSelected
            hasComposerOrSearchEditText = bfs.hasBlockingEditText
            bfsReelsMatch = bfs.positiveMatched
            bfsExclusion = bfs.negativeMatched
            visitedNodes = bfs.visitedNodes
            if (bfs.negativeIdMatched == "direct_") {
                lastDmContextMs = nowMs
            }
        }

        val eventClass = event.className?.toString() ?: ""
        val isActualReelsViewer = hasReelsViewerId ||
            bfsReelsMatch ||
            eventClass.contains("ClipsViewer", ignoreCase = true)

        // Require actual full-screen Reels viewer OR (Reels tab explicitly selected with no other tab/search/DM/story signals).
        val baseExcluded = isDmContext ||
            isStoriesUi ||
            isExploreOrSearch ||
            bfsExclusion ||
            hasComposerOrSearchEditText

        val isReelsUi = !baseExcluded &&
            (isActualReelsViewer || (selectedReelsTab && !otherTabSelected))
        val excluded = baseExcluded || (!isActualReelsViewer && otherTabSelected)

        if (!isReelsUi) {
            if (inInstagramReels &&
                (excluded ||
                    visitedNodes >= MIN_FULL_SCREEN_NODES ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            ) {
                Log.d(
                    TAG,
                    "Exited Instagram Reels (dm=$isDmContext stories=$isStoriesUi explore=$isExploreOrSearch otherTab=$otherTabSelected editText=$hasComposerOrSearchEditText nodes=$visitedNodes)"
                )
                resetPackageState(PKG_INSTAGRAM)
            }
            return if (inInstagramReels) {
                DetectionResult(true, false, inDmReelException, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        return handleInstagramReelsActive(
            isScrollEvent = isScrollEvent,
            event = event,
            selectedTabMatched = selectedReelsTab,
            nowMs = nowMs
        )
    }

    private fun handleInstagramReelsActive(
        isScrollEvent: Boolean,
        event: AccessibilityEvent,
        selectedTabMatched: Boolean,
        nowMs: Long
    ): DetectionResult {
        val wasInReels = inInstagramReels
        inInstagramReels = true
        lastActiveFeedPkg = PKG_INSTAGRAM

        if (!wasInReels) {
            val cameFromDm = (nowMs - lastDmContextMs) <= DM_CONTEXT_GRACE_MS && !selectedTabMatched
            if (cameFromDm) {
                inDmReelException = true
                lastCountedScrollMs[PKG_INSTAGRAM] = nowMs
                Log.d(TAG, "Entered Instagram Reels from DM (initial reel allowed)")
                return DetectionResult(true, true, isDmInitialReel = true, isDmSwipeOut = false)
            } else {
                inDmReelException = false
                val canCount = checkAndUpdateDebounce(PKG_INSTAGRAM, nowMs)
                Log.d(TAG, "Entered Instagram Reels viewer (count=$canCount)")
                return DetectionResult(true, canCount, isDmInitialReel = false, isDmSwipeOut = false)
            }
        }

        if (isScrollEvent) {
            val debouncedPass = checkScrollAdvance(PKG_INSTAGRAM, event, nowMs)
            if (!debouncedPass) {
                return DetectionResult(true, false, isDmInitialReel = false, isDmSwipeOut = false)
            }
            val wasDmSwipe = inDmReelException
            inDmReelException = false
            Log.d(TAG, "Instagram Reels swipe counted (wasDmSwipe=$wasDmSwipe)")
            return DetectionResult(true, true, isDmInitialReel = false, isDmSwipeOut = wasDmSwipe)
        }

        return DetectionResult(true, false, isDmInitialReel = inDmReelException, isDmSwipeOut = false)
    }

    private fun inspectYouTube(
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo?,
        isScrollEvent: Boolean,
        nowMs: Long
    ): DetectionResult {
        val sourceId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (isScrollEvent && (sourceId.contains("reel_watch") || sourceId.contains("shorts_"))) {
            val freshEntry = lastActiveFeedPkg != PKG_YOUTUBE
            lastActiveFeedPkg = PKG_YOUTUBE
            val shouldCount = checkScrollAdvance(PKG_YOUTUBE, event, nowMs)
            return DetectionResult(true, freshEntry || shouldCount, false, false)
        }

        if (rootNode == null) {
            return if (lastActiveFeedPkg == PKG_YOUTUBE) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val hasPrimaryId = hasAnyViewId(rootNode, PKG_YOUTUBE, YT_SHORTS_PRIMARY_IDS)
        var bfsMatched = false
        var otherTab = false
        var visitedNodes = 0
        if (!hasPrimaryId) {
            val bfs = quickScanGeneric(
                rootNode = rootNode,
                targetTabLabels = listOf("shorts", "shorts tab"),
                otherTabLabels = listOf("home", "subscriptions", "you", "library"),
                positiveSubstrings = listOf("reel_watch", "shorts_player"),
                negativeSubstrings = listOf("search_edit_text")
            )
            bfsMatched = bfs.positiveMatched || (bfs.selectedTargetTab && !bfs.otherTabSelected)
            otherTab = bfs.otherTabSelected || bfs.negativeMatched
            visitedNodes = bfs.visitedNodes
        }

        val eventClass = event.className?.toString() ?: ""
        val isShortsUi = !otherTab && (
            hasPrimaryId ||
                bfsMatched ||
                eventClass.contains("ReelWatch", ignoreCase = true)
            )

        if (!isShortsUi) {
            if (lastActiveFeedPkg == PKG_YOUTUBE &&
                (otherTab ||
                    visitedNodes >= MIN_FULL_SCREEN_NODES ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            ) {
                Log.d(TAG, "Exited YouTube Shorts (otherTab=$otherTab nodes=$visitedNodes)")
                resetPackageState(PKG_YOUTUBE)
            }
            return if (lastActiveFeedPkg == PKG_YOUTUBE) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val freshEntry = lastActiveFeedPkg != PKG_YOUTUBE
        lastActiveFeedPkg = PKG_YOUTUBE
        val shouldCount = if (freshEntry) {
            checkAndUpdateDebounce(PKG_YOUTUBE, nowMs)
        } else if (isScrollEvent) {
            checkScrollAdvance(PKG_YOUTUBE, event, nowMs)
        } else {
            false
        }
        return DetectionResult(true, shouldCount, false, false)
    }

    private fun inspectSnapchat(
        event: AccessibilityEvent,
        rootNode: AccessibilityNodeInfo?,
        isScrollEvent: Boolean,
        nowMs: Long
    ): DetectionResult {
        if (rootNode == null) {
            return if (lastActiveFeedPkg == PKG_SNAPCHAT) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val hasPrimaryId = hasAnyViewId(rootNode, PKG_SNAPCHAT, SNAPCHAT_SPOTLIGHT_IDS)
        var bfsMatched = false
        var otherTab = false
        var visitedNodes = 0
        if (!hasPrimaryId) {
            val bfs = quickScanGeneric(
                rootNode = rootNode,
                targetTabLabels = listOf("spotlight", "spotlight tab"),
                otherTabLabels = listOf("chat", "camera", "stories", "map"),
                positiveSubstrings = listOf("spotlight"),
                negativeSubstrings = listOf("chat_input", "friends_feed")
            )
            bfsMatched = bfs.positiveMatched || (bfs.selectedTargetTab && !bfs.otherTabSelected)
            otherTab = bfs.otherTabSelected || bfs.negativeMatched
            visitedNodes = bfs.visitedNodes
        }

        val isSpotlight = !otherTab && (hasPrimaryId || bfsMatched)
        if (!isSpotlight) {
            if (lastActiveFeedPkg == PKG_SNAPCHAT &&
                (otherTab ||
                    visitedNodes >= MIN_FULL_SCREEN_NODES ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            ) {
                Log.d(TAG, "Exited Snapchat Spotlight (otherTab=$otherTab nodes=$visitedNodes)")
                resetPackageState(PKG_SNAPCHAT)
            }
            return if (lastActiveFeedPkg == PKG_SNAPCHAT) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val freshEntry = lastActiveFeedPkg != PKG_SNAPCHAT
        lastActiveFeedPkg = PKG_SNAPCHAT
        val shouldCount = if (freshEntry) {
            checkAndUpdateDebounce(PKG_SNAPCHAT, nowMs)
        } else if (isScrollEvent) {
            checkScrollAdvance(PKG_SNAPCHAT, event, nowMs)
        } else {
            false
        }
        return DetectionResult(true, shouldCount, false, false)
    }

    private fun hasAnyViewId(
        rootNode: AccessibilityNodeInfo,
        packagePrefix: String,
        ids: List<String>
    ): Boolean {
        for (id in ids) {
            val found = rootNode.findAccessibilityNodeInfosByViewId("$packagePrefix:id/$id")
            if (!found.isNullOrEmpty()) return true
        }
        return false
    }

    private fun isNonFeedScrollSource(event: AccessibilityEvent): Boolean {
        val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
        return srcId.contains("comment") ||
            srcId.contains("caption") ||
            srcId.contains("description") ||
            srcId.contains("bottom_sheet") ||
            srcId.contains("reply") ||
            srcId.contains("share_sheet")
    }

    private fun isHorizontalScroll(event: AccessibilityEvent): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dx = abs(event.scrollDeltaX)
            val dy = abs(event.scrollDeltaY)
            if (dx > 0 && dx > dy) return true
        }
        return false
    }

    private fun checkScrollAdvance(
        packageName: String,
        event: AccessibilityEvent,
        nowMs: Long
    ): Boolean {
        val fromIdx = event.fromIndex
        if (fromIdx >= 0) {
            val prevIdx = lastScrollIndex[packageName]
            if (prevIdx != null && prevIdx == fromIdx) {
                return checkAndUpdateDebounce(packageName, nowMs)
            }
            lastScrollIndex[packageName] = fromIdx
        }
        return checkAndUpdateDebounce(packageName, nowMs)
    }

    private fun checkAndUpdateDebounce(packageName: String, nowMs: Long): Boolean {
        val last = lastCountedScrollMs[packageName] ?: 0L
        return if (nowMs - last >= SCROLL_DEBOUNCE_MS) {
            lastCountedScrollMs[packageName] = nowMs
            true
        } else {
            false
        }
    }

    private data class IgQuickScanResult(
        val positiveMatched: Boolean,
        val negativeMatched: Boolean,
        val negativeIdMatched: String?,
        val selectedReelsTab: Boolean,
        val otherTabSelected: Boolean,
        val hasBlockingEditText: Boolean,
        val visitedNodes: Int
    )

    private fun quickScanInstagram(
        rootNode: AccessibilityNodeInfo,
        checkReelsMatch: Boolean
    ): IgQuickScanResult {
        var positiveMatched = false
        var selectedReelsTab = false
        var otherTabSelected = false
        var hasBlockingEditText = false

        val otherTabLabels = setOf("home", "home tab", "search", "search and explore", "profile", "profile tab")
        val reelsTabLabels = setOf("reels", "reels tab")
        val negativeSubstrings = listOf("direct_", "reel_viewer", "story_viewer", "explore_", "search_edit")

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_BFS_NODES) {
            val node = queue.removeFirst()
            visited++

            val viewId = node.viewIdResourceName ?: ""
            if (viewId.isNotEmpty()) {
                for (neg in negativeSubstrings) {
                    if (viewId.contains(neg, ignoreCase = true)) {
                        return IgQuickScanResult(
                            positiveMatched = false,
                            negativeMatched = true,
                            negativeIdMatched = neg,
                            selectedReelsTab = false,
                            otherTabSelected = otherTabSelected,
                            hasBlockingEditText = hasBlockingEditText,
                            visitedNodes = visited
                        )
                    }
                }
                if (checkReelsMatch && !positiveMatched &&
                    IG_REEL_VIEWER_SUBSTRINGS.any { viewId.contains(it, ignoreCase = true) }
                ) {
                    positiveMatched = true
                }
            }

            // Search boxes and DM message composers indicate Explore/Search/DMs, not full-screen Reels.
            val className = node.className?.toString() ?: ""
            if (className.endsWith("EditText")) {
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.lowercase() ?: ""
                } else {
                    ""
                }
                if (!hint.contains("comment")) {
                    hasBlockingEditText = true
                }
            }

            val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
            val txt = node.text?.toString()?.trim()?.lowercase() ?: ""
            val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.stateDescription?.toString()?.trim()?.lowercase() ?: ""
            } else {
                ""
            }

            val isTabSelected = node.isSelected || stateDesc.contains("selected")
            if (isTabSelected) {
                if (otherTabLabels.contains(desc) || otherTabLabels.contains(txt)) {
                    otherTabSelected = true
                } else if (reelsTabLabels.contains(desc) || reelsTabLabels.contains(txt)) {
                    selectedReelsTab = true
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        return IgQuickScanResult(
            positiveMatched = positiveMatched,
            negativeMatched = false,
            negativeIdMatched = null,
            selectedReelsTab = selectedReelsTab,
            otherTabSelected = otherTabSelected,
            hasBlockingEditText = hasBlockingEditText,
            visitedNodes = visited
        )
    }

    private data class GenericScanResult(
        val positiveMatched: Boolean,
        val negativeMatched: Boolean,
        val selectedTargetTab: Boolean,
        val otherTabSelected: Boolean,
        val visitedNodes: Int
    )

    private fun quickScanGeneric(
        rootNode: AccessibilityNodeInfo,
        targetTabLabels: List<String>,
        otherTabLabels: List<String>,
        positiveSubstrings: List<String>,
        negativeSubstrings: List<String>
    ): GenericScanResult {
        var positiveMatched = false
        var negativeMatched = false
        var selectedTargetTab = false
        var otherTabSelected = false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_BFS_NODES) {
            val node = queue.removeFirst()
            visited++

            val viewId = node.viewIdResourceName ?: ""
            if (viewId.isNotEmpty()) {
                if (negativeSubstrings.any { viewId.contains(it, ignoreCase = true) }) {
                    negativeMatched = true
                    return GenericScanResult(false, true, false, otherTabSelected, visited)
                }
                if (positiveSubstrings.any { viewId.contains(it, ignoreCase = true) }) {
                    positiveMatched = true
                }
            }

            val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
            val txt = node.text?.toString()?.trim()?.lowercase() ?: ""
            val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.stateDescription?.toString()?.trim()?.lowercase() ?: ""
            } else {
                ""
            }

            val isTabSelected = node.isSelected || stateDesc.contains("selected")
            if (isTabSelected) {
                if (otherTabLabels.any { it == desc || it == txt }) {
                    otherTabSelected = true
                } else if (targetTabLabels.any { it == desc || it == txt }) {
                    selectedTargetTab = true
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        return GenericScanResult(
            positiveMatched = positiveMatched,
            negativeMatched = negativeMatched,
            selectedTargetTab = selectedTargetTab,
            otherTabSelected = otherTabSelected,
            visitedNodes = visited
        )
    }
}
