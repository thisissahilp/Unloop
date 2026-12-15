package com.example.scroll_guard.detectors

import android.graphics.Rect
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
        private const val DM_CONTEXT_GRACE_MS = 15_000L
        private const val MAX_BFS_NODES = 140

        // Exclusive full-screen Reels viewer containers (ordered most-common first).
        private val IG_REEL_VIEWER_IDS = listOf(
            "clips_viewer_view_pager",
            "clips_viewer_root",
            "clips_viewer_video_layout"
        )

        // Instagram Stories use "reel_viewer_*" / "story_viewer_*".
        private val IG_STORY_PRIMARY_IDS = listOf(
            "reel_viewer_root",
            "reel_viewer_media_container",
            "story_viewer_root"
        )

        private val IG_DM_PRIMARY_IDS = listOf(
            "direct_thread_content_root",
            "direct_thread_content_below_action_bar",
            "direct_thread_header",
            "direct_thread_lazy_column_host",
            "thread_view_root",
            "thread_fragment_container",
            "message_thread_container",
            "message_list_refresh_container",
            "message_list",
            "message_composer_bar",
            "direct_inbox_recycler_view",
            "row_thread_composer_edittext"
        )

        private val IG_EXPLORE_SEARCH_IDS = listOf(
            "action_bar_search_edit_text",
            "search_edit_text",
            "search_bar_real_field",
            "explore_grid_recycler_view",
            "discovery_recycler_view",
            "search_results_list"
        )

        private val IG_HOME_FEED_IDS = listOf(
            "feed_recycler",
            "main_feed_recycler_view",
            "row_feed_photo_profile_name",
            "row_feed_button_like",
            "row_feed_profile_header"
        )

        // Excludes reel_recycler which appears as a horizontal Shorts shelf on YouTube Home.
        private val YT_SHORTS_PRIMARY_IDS = listOf(
            "reel_watch_player",
            "reel_player_page_container",
            "shorts_player_container",
            "reel_player_underlay"
        )

        // Excludes generic "opera_" (Stories) and "spotlight_tab" (bottom nav button); matches Spotlight player/feed only.
        private val SNAPCHAT_SPOTLIGHT_IDS = listOf(
            "spotlight_feed",
            "spotlight_player",
            "spotlight_opera_view",
            "spotlight_video_container"
        )

        private val SNAPCHAT_EXCLUSION_IDS = listOf(
            "chat_input_text_field",
            "chat_message_list",
            "friends_feed_recycler",
            "camera_capture_button",
            "discover_feed_recycler",
            "snap_map_container"
        )
    }

    private var lastDmContextMs: Long = 0L
    private var lastIgScreenWasDm: Boolean = false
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
            lastIgScreenWasDm = false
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

        // For Instagram, strictly require rootInActiveWindow (never fall back to event.source).
        if (packageName == PKG_INSTAGRAM) {
            return inspectInstagram(event, rootNode, isScrollEvent, nowMs)
        }

        val effectiveRoot = rootNode ?: event.source
        return when (packageName) {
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
        // Ultra-fast exit on scroll source viewId belonging to DMs, Stories, Explore, or Home.
        val sourceId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (sourceId.isNotEmpty()) {
            if (sourceId.contains("direct_thread") ||
                sourceId.contains("direct_inbox") ||
                sourceId.contains("message_list") ||
                sourceId.contains("message_thread") ||
                sourceId.contains("thread_view") ||
                sourceId.contains("row_thread_composer")
            ) {
                if (inInstagramReels) {
                    Log.i(TAG, "Fast exit Instagram Reels -> DM ($sourceId)")
                    resetPackageState(PKG_INSTAGRAM)
                }
                lastDmContextMs = nowMs
                lastIgScreenWasDm = true
                if (isScrollEvent) {
                    Log.i(
                        TAG,
                        "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} sourceId=$sourceId rootNull=${rootNode == null} inInstagramReels=false result=IGNORED(dm_source)"
                    )
                }
                return DetectionResult(false, false, false, false)
            }
            if (sourceId.contains("reel_viewer_root") ||
                sourceId.contains("story_viewer")
            ) {
                if (inInstagramReels) {
                    Log.i(TAG, "Fast exit Instagram Reels -> Stories ($sourceId)")
                    resetPackageState(PKG_INSTAGRAM)
                }
                lastIgScreenWasDm = false
                lastDmContextMs = 0L
                if (isScrollEvent) {
                    Log.i(
                        TAG,
                        "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} sourceId=$sourceId rootNull=${rootNode == null} inInstagramReels=false result=IGNORED(stories_source)"
                    )
                }
                return DetectionResult(false, false, false, false)
            }
        }

        if (rootNode == null) {
            if (isScrollEvent) {
                Log.i(
                    TAG,
                    "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} rootNull=true inInstagramReels=$inInstagramReels result=IGNORED(null_root)"
                )
            }
            return if (inInstagramReels) {
                DetectionResult(true, false, inDmReelException, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val rootBounds = Rect()
        rootNode.getBoundsInScreen(rootBounds)

        // Check exclusive full-screen Reels viewer first so background Home/Explore fragments
        // underneath pushed Reels do not suppress active full-screen Reels.
        val matchedReelsViewerId = findVisibleFullScreenViewId(
            rootNode = rootNode,
            packagePrefix = PKG_INSTAGRAM,
            ids = IG_REEL_VIEWER_IDS,
            rootBounds = rootBounds
        )
        val hasExclusiveReelsViewer = matchedReelsViewerId != null

        val isBackgroundFeedSource = sourceId.contains("explore_grid") ||
            sourceId.contains("search_results") ||
            sourceId.contains("feed_recycler") ||
            sourceId.contains("main_feed") ||
            sourceId.contains("row_feed")
        if (isBackgroundFeedSource && !hasExclusiveReelsViewer) {
            if (inInstagramReels) {
                Log.i(TAG, "Fast exit Instagram Reels -> Home/Explore ($sourceId)")
                resetPackageState(PKG_INSTAGRAM)
            }
            lastIgScreenWasDm = false
            lastDmContextMs = 0L
            if (isScrollEvent) {
                Log.i(
                    TAG,
                    "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} sourceId=$sourceId rootNull=false inInstagramReels=false result=IGNORED(non_reels_source)"
                )
            }
            return DetectionResult(false, false, false, false)
        }

        // Inspect visible DM, Stories, and (when no full-screen viewer) Home/Explore exclusions.
        val isDmContext = hasVisibleViewId(rootNode, PKG_INSTAGRAM, IG_DM_PRIMARY_IDS, rootBounds)
        val isStoriesUi = hasVisibleViewId(rootNode, PKG_INSTAGRAM, IG_STORY_PRIMARY_IDS, rootBounds)
        val isExploreOrSearch = if (hasExclusiveReelsViewer) {
            false
        } else {
            hasVisibleViewId(rootNode, PKG_INSTAGRAM, IG_EXPLORE_SEARCH_IDS, rootBounds)
        }
        val isHomeFeed = if (hasExclusiveReelsViewer) {
            false
        } else {
            hasVisibleViewId(rootNode, PKG_INSTAGRAM, IG_HOME_FEED_IDS, rootBounds)
        }
        val bfs = quickScanInstagram(
            rootNode = rootNode,
            rootBounds = rootBounds,
            ignoreHomeAndExplore = hasExclusiveReelsViewer
        )

        val dmNegPrefixes = listOf(
            "direct_thread_",
            "direct_inbox_",
            "thread_view_",
            "message_thread_",
            "message_list",
            "inbox_refreshable",
            "row_thread_composer"
        )
        val dmSignal = isDmContext || dmNegPrefixes.any { bfs.negativeIdMatched?.startsWith(it) == true || bfs.negativeIdMatched?.contains(it, ignoreCase = true) == true }
        val nonDmExclusionSignal = isHomeFeed ||
            isExploreOrSearch ||
            isStoriesUi ||
            bfs.otherTabSelected

        val hasAnyExclusion = isDmContext ||
            isStoriesUi ||
            bfs.negativeMatched ||
            bfs.hasBlockingEditText ||
            (!hasExclusiveReelsViewer && (isExploreOrSearch || isHomeFeed || bfs.otherTabSelected))

        // Strictly require an exclusive visible full-screen Reels viewer ID; ignore background Home/Explore when active.
        val isReelsUi = hasExclusiveReelsViewer && !hasAnyExclusion

        if (!isReelsUi) {
            val matchedNeg = bfs.negativeIdMatched?.lowercase() ?: ""
            val reason = when {
                dmSignal -> "dm"
                isHomeFeed || matchedNeg.contains("feed_recycler") || matchedNeg.contains("main_feed") || matchedNeg.contains("row_feed_") -> "home"
                isExploreOrSearch || matchedNeg.contains("explore_") || matchedNeg.contains("discovery_") || matchedNeg.contains("search_edit") || matchedNeg.contains("search_bar") -> "explore"
                isStoriesUi || matchedNeg.contains("reel_viewer_root") || matchedNeg.contains("story_viewer") -> "stories"
                bfs.otherTabSelected -> "other_tab"
                bfs.hasBlockingEditText -> "edit_text"
                bfs.negativeMatched -> "excl_${bfs.negativeIdMatched}"
                !hasExclusiveReelsViewer -> "no_viewer_id"
                else -> "not_fullscreen_reels"
            }
            if (isScrollEvent) {
                Log.i(
                    TAG,
                    "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} visitedNodes=${bfs.visitedNodes} viewerId=$matchedReelsViewerId isReelsUi=false isHomeFeed=$isHomeFeed isExploreOrSearch=$isExploreOrSearch isDmContext=$isDmContext otherTab=${bfs.otherTabSelected} inInstagramReels=$inInstagramReels result=IGNORED($reason)"
                )
            }
            if (inInstagramReels) {
                Log.i(
                    TAG,
                    "Exited Instagram Reels (reason=$reason viewerId=$matchedReelsViewerId otherTab=${bfs.otherTabSelected} editText=${bfs.hasBlockingEditText} nodes=${bfs.visitedNodes})"
                )
                resetPackageState(PKG_INSTAGRAM)
            }
            if (dmSignal) {
                lastDmContextMs = nowMs
                lastIgScreenWasDm = true
            } else if (nonDmExclusionSignal) {
                lastIgScreenWasDm = false
                lastDmContextMs = 0L
            }
            return DetectionResult(false, false, false, false)
        }

        // If a background Home/Explore recycler emitted a scroll while full-screen Reels is active, ignore without hiding.
        val countThisScroll = isScrollEvent && !isBackgroundFeedSource
        return handleInstagramReelsActive(
            isScrollEvent = countThisScroll,
            event = event,
            selectedTabMatched = bfs.selectedReelsTab,
            matchedViewerId = matchedReelsViewerId ?: "",
            nowMs = nowMs
        )
    }

    private fun handleInstagramReelsActive(
        isScrollEvent: Boolean,
        event: AccessibilityEvent,
        selectedTabMatched: Boolean,
        matchedViewerId: String,
        nowMs: Long
    ): DetectionResult {
        val wasInReels = inInstagramReels
        inInstagramReels = true
        lastActiveFeedPkg = PKG_INSTAGRAM

        if (!wasInReels) {
            val cameFromDm = !selectedTabMatched &&
                (lastIgScreenWasDm || (nowMs - lastDmContextMs) <= DM_CONTEXT_GRACE_MS)
            lastIgScreenWasDm = false
            if (cameFromDm) {
                inDmReelException = true
                lastCountedScrollMs[PKG_INSTAGRAM] = nowMs
                Log.i(TAG, "Entered Instagram Reels from DM (viewerId=$matchedViewerId initial reel allowed)")
                return DetectionResult(true, true, isDmInitialReel = true, isDmSwipeOut = false)
            } else {
                inDmReelException = false
                val canCount = checkAndUpdateDebounce(PKG_INSTAGRAM, nowMs)
                Log.i(TAG, "Entered Instagram Reels viewer (viewerId=$matchedViewerId count=$canCount)")
                return DetectionResult(true, canCount, isDmInitialReel = false, isDmSwipeOut = false)
            }
        }

        if (isScrollEvent) {
            val debouncedPass = checkScrollAdvance(PKG_INSTAGRAM, event, nowMs)
            if (!debouncedPass) {
                Log.i(
                    TAG,
                    "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} viewerId=$matchedViewerId isReelsUi=true inInstagramReels=$inInstagramReels result=IGNORED(debounce)"
                )
                return DetectionResult(true, false, isDmInitialReel = false, isDmSwipeOut = false)
            }
            val wasDmSwipe = inDmReelException
            inDmReelException = false
            Log.i(
                TAG,
                "IG_SCROLL pkg=$PKG_INSTAGRAM eventType=${event.eventType} viewerId=$matchedViewerId isReelsUi=true inInstagramReels=$inInstagramReels wasDmSwipe=$wasDmSwipe result=COUNTED"
            )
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
            if (lastActiveFeedPkg == PKG_YOUTUBE && otherTab) {
                Log.i(TAG, "Exited YouTube Shorts (otherTab=$otherTab nodes=$visitedNodes)")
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
        val sourceId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (sourceId.isNotEmpty() &&
            (sourceId.contains("chat") ||
                sourceId.contains("friends_feed") ||
                sourceId.contains("discover") ||
                sourceId.contains("stories") ||
                sourceId.contains("snap_map") ||
                sourceId.contains("camera"))
        ) {
            if (lastActiveFeedPkg == PKG_SNAPCHAT) {
                Log.i(TAG, "Fast exit Snapchat Spotlight -> $sourceId")
                resetPackageState(PKG_SNAPCHAT)
            }
            return DetectionResult(false, false, false, false)
        }

        if (rootNode == null) {
            return if (lastActiveFeedPkg == PKG_SNAPCHAT) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        val hasExclusionId = hasAnyViewId(rootNode, PKG_SNAPCHAT, SNAPCHAT_EXCLUSION_IDS)
        val hasPrimaryId = !hasExclusionId &&
            hasAnyViewId(rootNode, PKG_SNAPCHAT, SNAPCHAT_SPOTLIGHT_IDS)

        var bfsMatched = false
        var otherTab = false
        var visitedNodes = 0
        if (!hasExclusionId) {
            val bfs = quickScanGeneric(
                rootNode = rootNode,
                targetTabLabels = listOf("spotlight", "spotlight tab", "spotlight feed"),
                otherTabLabels = listOf("chat", "chats", "camera", "stories", "discover", "map", "for you"),
                positiveSubstrings = if (hasPrimaryId) emptyList() else listOf("spotlight_feed", "spotlight_player", "spotlight_"),
                negativeSubstrings = listOf("chat_input", "friends_feed", "chat_message", "discover_feed"),
                maxNodes = 300
            )
            bfsMatched = bfs.positiveMatched || (bfs.selectedTargetTab && !bfs.otherTabSelected)
            otherTab = bfs.otherTabSelected || bfs.negativeMatched || bfs.hasEditText
            visitedNodes = bfs.visitedNodes
        }

        val isSpotlight = !hasExclusionId && !otherTab && (hasPrimaryId || bfsMatched)
        if (!isSpotlight) {
            if (lastActiveFeedPkg == PKG_SNAPCHAT && (hasExclusionId || otherTab)) {
                Log.i(TAG, "Exited Snapchat Spotlight (excl=$hasExclusionId otherTab=$otherTab nodes=$visitedNodes)")
                resetPackageState(PKG_SNAPCHAT)
            }
            return if (lastActiveFeedPkg == PKG_SNAPCHAT) {
                DetectionResult(true, false, false, false)
            } else {
                DetectionResult(false, false, false, false)
            }
        }

        lastActiveFeedPkg = PKG_SNAPCHAT
        // Count Snapchat Spotlight ONLY on genuine vertical Spotlight scrolls (never on tab switches).
        val shouldCount = if (isScrollEvent) {
            checkScrollAdvance(PKG_SNAPCHAT, event, nowMs)
        } else {
            false
        }
        if (shouldCount) {
            Log.i(TAG, "Snapchat Spotlight scroll counted")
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

    private fun isNodeVisibleOnScreen(
        node: AccessibilityNodeInfo,
        rootBounds: Rect
    ): Boolean {
        if (!node.isVisibleToUser) return false
        if (rootBounds.isEmpty) return true
        val nodeBounds = Rect()
        node.getBoundsInScreen(nodeBounds)
        if (nodeBounds.isEmpty) return false
        return nodeBounds.right > rootBounds.left + 4 &&
            nodeBounds.left < rootBounds.right - 4 &&
            nodeBounds.bottom > rootBounds.top + 4 &&
            nodeBounds.top < rootBounds.bottom - 4
    }

    private fun hasVisibleViewId(
        rootNode: AccessibilityNodeInfo,
        packagePrefix: String,
        ids: List<String>,
        rootBounds: Rect
    ): Boolean {
        for (id in ids) {
            val found = rootNode.findAccessibilityNodeInfosByViewId("$packagePrefix:id/$id")
            if (found.isNullOrEmpty()) continue
            for (node in found) {
                if (isNodeVisibleOnScreen(node, rootBounds)) return true
            }
        }
        return false
    }

    private fun findVisibleFullScreenViewId(
        rootNode: AccessibilityNodeInfo,
        packagePrefix: String,
        ids: List<String>,
        rootBounds: Rect
    ): String? {
        val nodeBounds = Rect()
        val hasRootBounds = !rootBounds.isEmpty
        val minWidth = (rootBounds.width() * 0.75f).toInt()
        val minHeight = (rootBounds.height() * 0.65f).toInt()
        for (id in ids) {
            val found = rootNode.findAccessibilityNodeInfosByViewId("$packagePrefix:id/$id")
            if (found.isNullOrEmpty()) continue
            for (node in found) {
                if (!node.isVisibleToUser) continue
                node.getBoundsInScreen(nodeBounds)
                if (nodeBounds.isEmpty) continue
                if (hasRootBounds) {
                    val intersects = nodeBounds.right > rootBounds.left &&
                        nodeBounds.left < rootBounds.right &&
                        nodeBounds.bottom > rootBounds.top &&
                        nodeBounds.top < rootBounds.bottom
                    if (!intersects) continue
                    if (nodeBounds.width() < minWidth || nodeBounds.height() < minHeight) continue
                }
                return id
            }
        }
        return null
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
        val negativeMatched: Boolean,
        val negativeIdMatched: String?,
        val selectedReelsTab: Boolean,
        val otherTabSelected: Boolean,
        val hasBlockingEditText: Boolean,
        val visitedNodes: Int
    )

    private fun quickScanInstagram(
        rootNode: AccessibilityNodeInfo,
        rootBounds: Rect,
        ignoreHomeAndExplore: Boolean
    ): IgQuickScanResult {
        var selectedReelsTab = false
        var otherTabSelected = false
        var hasBlockingEditText = false

        val otherTabLabels = setOf(
            "home",
            "home tab",
            "search",
            "search and explore",
            "profile",
            "profile tab",
            "messages",
            "direct"
        )
        val reelsTabLabels = setOf("reels", "reels tab")
        val alwaysExcludedSubstrings = listOf(
            "direct_thread_",
            "direct_inbox_",
            "thread_view_",
            "message_thread_",
            "message_list",
            "inbox_refreshable",
            "row_thread_composer",
            "reel_viewer_root",
            "reel_viewer_media_container",
            "story_viewer_root",
            "comment_list",
            "comments_bottom_sheet"
        )
        val homeExploreSubstrings = listOf(
            "explore_grid_",
            "discovery_recycler",
            "search_edit",
            "search_bar",
            "feed_recycler",
            "main_feed",
            "row_feed_",
            "profile_header"
        )
        val negativeSubstrings = if (ignoreHomeAndExplore) {
            alwaysExcludedSubstrings
        } else {
            alwaysExcludedSubstrings + homeExploreSubstrings
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_BFS_NODES) {
            val node = queue.removeFirst()
            if (!isNodeVisibleOnScreen(node, rootBounds)) continue
            visited++

            val viewId = node.viewIdResourceName ?: ""
            if (viewId.isNotEmpty()) {
                for (neg in negativeSubstrings) {
                    if (viewId.contains(neg, ignoreCase = true)) {
                        val shortViewId = viewId.substringAfterLast('/')
                        return IgQuickScanResult(
                            negativeMatched = true,
                            negativeIdMatched = shortViewId,
                            selectedReelsTab = false,
                            otherTabSelected = otherTabSelected,
                            hasBlockingEditText = hasBlockingEditText,
                            visitedNodes = visited
                        )
                    }
                }
            }

            // Any EditText (search bar, DM composer, or comment box) indicates user is not in pure stream viewing.
            val className = node.className?.toString() ?: ""
            if (className.endsWith("EditText")) {
                hasBlockingEditText = true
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
        val hasEditText: Boolean,
        val visitedNodes: Int
    )

    private fun quickScanGeneric(
        rootNode: AccessibilityNodeInfo,
        targetTabLabels: List<String>,
        otherTabLabels: List<String>,
        positiveSubstrings: List<String>,
        negativeSubstrings: List<String>,
        maxNodes: Int = MAX_BFS_NODES
    ): GenericScanResult {
        var positiveMatched = false
        var negativeMatched = false
        var selectedTargetTab = false
        var otherTabSelected = false
        var hasEditText = false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0

        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++

            val viewId = node.viewIdResourceName ?: ""
            if (viewId.isNotEmpty()) {
                if (negativeSubstrings.any { viewId.contains(it, ignoreCase = true) }) {
                    negativeMatched = true
                    return GenericScanResult(false, true, false, otherTabSelected, hasEditText, visited)
                }
                if (positiveSubstrings.any { viewId.contains(it, ignoreCase = true) }) {
                    positiveMatched = true
                }
            }

            if (node.className?.toString()?.endsWith("EditText") == true) {
                hasEditText = true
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
            hasEditText = hasEditText,
            visitedNodes = visited
        )
    }
}
