package com.example.scroll_guard.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.example.scroll_guard.detectors.BrowserUrlDetector
import com.example.scroll_guard.detectors.FeedDetector
import com.example.scroll_guard.engine.BudgetAndWindowEngine
import com.example.scroll_guard.overlay.FloatingReelPillOverlay
import com.example.scroll_guard.overlay.OverlayManager
import com.example.scroll_guard.stats.UsageStatsHelper

class ScrollGuardAccessibilityService : AccessibilityService() {

    private lateinit var engine: BudgetAndWindowEngine
    private lateinit var feedDetector: FeedDetector
    private lateinit var browserUrlDetector: BrowserUrlDetector
    private lateinit var overlayManager: OverlayManager
    private lateinit var floatingPill: FloatingReelPillOverlay
    private lateinit var usageStatsHelper: UsageStatsHelper

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastForegroundPkg: String? = null
    private var activeFeedPkg: String? = null
    private val lastAppSeenMs = HashMap<String, Long>()
    private val lastContentScanMs = HashMap<String, Long>()
    private val promptShownForVisit = HashSet<String>()
    private var lastGlobalBackMs: Long = 0L

    private val pillWatchdogRunnable = object : Runnable {
        override fun run() {
            if (!::floatingPill.isInitialized || !floatingPill.isShowing()) return
            val nowMs = System.currentTimeMillis()
            val expectedPkg = activeFeedPkg
            val currentWindowPkg = rootInActiveWindow?.packageName?.toString()
            val leftFeedApp = expectedPkg == null ||
                (currentWindowPkg != null && currentWindowPkg != expectedPkg)

            if (leftFeedApp || engine.isGuiltFreeActive(nowMs) || engine.isFeedBlocked(nowMs)) {
                hideFloatingPill()
                return
            }
            mainHandler.postDelayed(this, PILL_WATCHDOG_MS)
        }
    }

    companion object {
        private const val TAG_FEED = "UnloopFeed"
        private const val TAG_PILL = "UnloopPill"
        private const val VISIT_GAP_RESET_MS = 15_000L
        private const val BACK_ACTION_DEBOUNCE_MS = 1200L
        private const val PILL_WATCHDOG_MS = 250L
        private const val CONTENT_SCAN_THROTTLE_MS = 320L
        private const val STALE_CONTENT_EVENT_MS = 350L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        engine = BudgetAndWindowEngine(this)
        feedDetector = FeedDetector()
        browserUrlDetector = BrowserUrlDetector()
        overlayManager = OverlayManager(this)
        floatingPill = FloatingReelPillOverlay(this)
        usageStatsHelper = UsageStatsHelper(this)
        Log.i(TAG_FEED, "ScrollGuardAccessibilityService connected; overlayGranted=${floatingPill.canDrawOverlays()}")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val eventType = event.eventType

        // Drop stale queued TYPE_WINDOW_CONTENT_CHANGED events so closed/switched screens never lag.
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && event.eventTime > 0L) {
            val ageMs = SystemClock.uptimeMillis() - event.eventTime
            if (ageMs > STALE_CONTENT_EVENT_MS) {
                return
            }
        }

        val rootNode = rootInActiveWindow
        val activeWindowPkg = rootNode?.packageName?.toString()
        if (activeWindowPkg != null && activeWindowPkg != pkg) {
            // Event came from a background or closing package while another window is already active.
            if (activeFeedPkg != null && activeWindowPkg != activeFeedPkg) {
                hideFloatingPill()
            }
            return
        }

        val nowMs = System.currentTimeMillis()
        engine.ensureDailyReset(nowMs)

        // Track foreground transitions and visit gaps so Intentionality Prompt fires cleanly per visit.
        val prevSeen = lastAppSeenMs[pkg] ?: 0L
        val isNewVisit = (lastForegroundPkg != pkg) || (nowMs - prevSeen > VISIT_GAP_RESET_MS)
        if (lastForegroundPkg != null && lastForegroundPkg != pkg) {
            promptShownForVisit.remove(lastForegroundPkg)
            feedDetector.resetPackageState(lastForegroundPkg)
            overlayManager.hideGreyscaleOverlay()
            hideFloatingPill()
        }
        if (isNewVisit) {
            promptShownForVisit.remove(pkg)
        }
        lastForegroundPkg = pkg
        lastAppSeenMs[pkg] = nowMs

        // If Guilt-Free window is active, relax all feed blocks and overlays immediately.
        if (engine.isGuiltFreeActive(nowMs)) {
            overlayManager.hideAllOverlays()
            hideFloatingPill()
            return
        }

        // 1. Intentionality prompt on Instagram / YouTube / Snapchat entry.
        if ((pkg == FeedDetector.PKG_INSTAGRAM ||
                pkg == FeedDetector.PKG_YOUTUBE ||
                pkg == FeedDetector.PKG_SNAPCHAT) &&
            engine.isAppEnabled(pkg) &&
            engine.isIntentionalityPromptEnabled() &&
            !promptShownForVisit.contains(pkg) &&
            (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || isNewVisit)
        ) {
            promptShownForVisit.add(pkg)
            val label = when (pkg) {
                FeedDetector.PKG_INSTAGRAM -> "Instagram"
                FeedDetector.PKG_YOUTUBE -> "YouTube"
                else -> "Snapchat"
            }
            Log.i(TAG_FEED, "Showing Intentionality Prompt for $label (eventType=$eventType isNewVisit=$isNewVisit)")
            overlayManager.showIntentionalityPrompt(
                appLabel = label,
                onDmOrSearch = { /* Intentional use granted for this visit */ },
                onStudyOrLecture = { /* Intentional use granted for this visit */ },
                onJustBored = {
                    engine.recordJustBoredAbort(System.currentTimeMillis())
                    promptShownForVisit.remove(pkg)
                    overlayManager.hideGreyscaleOverlay()
                    hideFloatingPill()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            )
        }

        // Throttle high-frequency TYPE_WINDOW_CONTENT_CHANGED scans; never throttle state changes or scrolls.
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val lastScan = lastContentScanMs[pkg] ?: 0L
            if (nowMs - lastScan < CONTENT_SCAN_THROTTLE_MS) {
                return
            }
            lastContentScanMs[pkg] = nowMs
        }

        // 2. Browser URL fallback blocking & floating pill sync.
        if (browserUrlDetector.isBrowserPackage(pkg)) {
            if (!engine.isBrowserUrlBlockingEnabled()) {
                hideFloatingPill()
                return
            }
            val screenHeight = resources.displayMetrics.heightPixels
            val onShortFormUrl = browserUrlDetector.isShortFormUrlActive(rootNode, pkg, screenHeight)
            if (!onShortFormUrl) {
                hideFloatingPill()
                return
            }
            if (!engine.isFeedBlocked(nowMs)) {
                showOrUpdateFloatingPill(pkg, nowMs)
            } else {
                hideFloatingPill()
            }
            val matchedUrl = browserUrlDetector.inspectForBlockedUrl(rootNode, pkg, screenHeight, nowMs)
            if (matchedUrl != null) {
                engine.recordBlockedBrowserUrl(nowMs)
                hideFloatingPill()
                triggerBackWithDebounce(nowMs)
                if (engine.isFeedBlocked(nowMs)) {
                    presentCooldownOverlay(nowMs)
                }
            }
            return
        }

        // 3. Short-video feed detection & DM Reel exception.
        if (feedDetector.isTrackedFeedPackage(pkg)) {
            if (!engine.isAppEnabled(pkg)) {
                overlayManager.hideGreyscaleOverlay()
                hideFloatingPill()
                return
            }

            val result = feedDetector.inspect(event, rootNode, pkg, nowMs)
            if (!result.isShortFeed) {
                overlayManager.hideGreyscaleOverlay()
                hideFloatingPill()
                return
            }

            if (result.shouldEvaluateBudget) {
                val decision = engine.recordFeedInteraction(
                    nowMs = nowMs,
                    isDmInitialReel = result.isDmInitialReel
                )
                when (decision) {
                    BudgetAndWindowEngine.FeedDecision.BLOCK_SESSION_CAP,
                    BudgetAndWindowEngine.FeedDecision.BLOCK_DAILY_CAP,
                    BudgetAndWindowEngine.FeedDecision.BLOCK_COOLDOWN_ACTIVE -> {
                        hideFloatingPill()
                        triggerBackWithDebounce(nowMs)
                        presentCooldownOverlay(nowMs)
                    }
                    BudgetAndWindowEngine.FeedDecision.ALLOW,
                    BudgetAndWindowEngine.FeedDecision.ALLOW_DM_INITIAL -> {
                        showOrUpdateFloatingPill(pkg, nowMs)
                        if (engine.shouldShowGreyscale(nowMs)) {
                            overlayManager.showGreyscaleOverlay()
                        } else {
                            overlayManager.hideGreyscaleOverlay()
                        }
                    }
                }
            } else if (engine.isFeedBlocked(nowMs) && !result.isDmInitialReel) {
                hideFloatingPill()
                triggerBackWithDebounce(nowMs)
                presentCooldownOverlay(nowMs)
            } else {
                if (!engine.isFeedBlocked(nowMs)) {
                    showOrUpdateFloatingPill(pkg, nowMs)
                } else {
                    hideFloatingPill()
                }
                if (engine.shouldShowGreyscale(nowMs)) {
                    overlayManager.showGreyscaleOverlay()
                }
            }
        }
    }

    private fun showOrUpdateFloatingPill(pkg: String, nowMs: Long) {
        if (!::floatingPill.isInitialized) return
        if (!floatingPill.canDrawOverlays()) {
            Log.w(TAG_PILL, "Overlay permission missing for $pkg; cannot display floating pill")
            return
        }
        activeFeedPkg = pkg
        val counts = engine.getLiveCounts(nowMs)
        floatingPill.showOrUpdate(
            sessionCount = counts.sessionCount,
            sessionCap = counts.sessionCap,
            dailyCount = counts.dailyCount,
            dailyCap = counts.dailyCap
        )
        mainHandler.removeCallbacks(pillWatchdogRunnable)
        mainHandler.postDelayed(pillWatchdogRunnable, PILL_WATCHDOG_MS)
    }

    private fun hideFloatingPill() {
        activeFeedPkg = null
        mainHandler.removeCallbacks(pillWatchdogRunnable)
        if (::floatingPill.isInitialized) {
            floatingPill.hide()
        }
    }

    private fun triggerBackWithDebounce(nowMs: Long) {
        if (nowMs - lastGlobalBackMs < BACK_ACTION_DEBOUNCE_MS) return
        lastGlobalBackMs = nowMs
        mainHandler.post {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun presentCooldownOverlay(nowMs: Long) {
        hideFloatingPill()
        val summary = usageStatsHelper.computeDailySummary(
            dailyReelsCount = engine.prefs.getInt("dailyCount", 0),
            reelsBlockedToday = engine.prefs.getInt("reelsBlockedToday", 0),
            replacementPackage = engine.getReplacementPackage()
        )
        val stats = engine.getDashboardStatsMap(
            shortVideoMinutesToday = summary.shortVideoMinutesToday,
            productiveMinutesToday = summary.productiveMinutesToday,
            focusScore = summary.focusScore,
            nowMs = nowMs
        )
        val isDailyLocked = stats["isDailyLocked"] as? Boolean ?: false
        val remainingSec = stats["cooldownRemainingSeconds"] as? Int ?: 0
        val blockedToday = stats["reelsBlockedToday"] as? Int ?: 0
        val savedSec = stats["timeSavedSeconds"] as? Int ?: 0

        overlayManager.showCooldownOverlay(
            isDailyLocked = isDailyLocked,
            cooldownRemainingSeconds = remainingSec,
            reelsBlockedToday = blockedToday,
            timeSavedSeconds = savedSec,
            replacementAppName = engine.getReplacementAppName(),
            onLaunchReplacement = { launchReplacementOrApp() },
            onGoHome = { performGlobalAction(GLOBAL_ACTION_HOME) }
        )
    }

    private fun launchReplacementOrApp() {
        val pkg = engine.getReplacementPackage()
        val intent = if (pkg.isNotBlank()) {
            packageManager.getLaunchIntentForPackage(pkg)
        } else {
            packageManager.getLaunchIntentForPackage(packageName)
        }
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {
        hideFloatingPill()
        if (::overlayManager.isInitialized) {
            overlayManager.hideAllOverlays()
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        hideFloatingPill()
        if (::overlayManager.isInitialized) {
            overlayManager.hideAllOverlays()
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        hideFloatingPill()
        if (::overlayManager.isInitialized) {
            overlayManager.hideAllOverlays()
        }
    }
}
