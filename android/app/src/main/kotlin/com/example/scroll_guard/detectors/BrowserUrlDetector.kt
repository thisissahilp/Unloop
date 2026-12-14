package com.example.scroll_guard.detectors

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

class BrowserUrlDetector {

    companion object {
        val SUPPORTED_BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "org.mozilla.firefox",
            "com.sec.android.app.sbrowser",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.opera.browser"
        )

        private val ADDRESS_BAR_IDS = mapOf(
            "com.android.chrome" to "com.android.chrome:id/url_bar",
            "com.chrome.beta" to "com.chrome.beta:id/url_bar",
            "com.chrome.dev" to "com.chrome.dev:id/url_bar",
            "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.brave.browser" to "com.brave.browser:id/url_bar",
            "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
            "com.opera.browser" to "com.opera.browser:id/url_field"
        )

        private val BLOCKED_URL_PATTERNS = listOf(
            "instagram.com/reels",
            "instagram.com/reel/",
            "youtube.com/shorts",
            "m.youtube.com/shorts"
        )

        private const val TRIGGER_DEBOUNCE_MS = 1500L
    }

    private var lastTriggerMs: Long = 0L

    fun isBrowserPackage(packageName: String): Boolean {
        return SUPPORTED_BROWSER_PACKAGES.contains(packageName)
    }

    fun isShortFormUrlActive(
        rootNode: AccessibilityNodeInfo?,
        packageName: String,
        screenHeightPx: Int
    ): Boolean {
        if (rootNode == null || !isBrowserPackage(packageName)) return false
        val urlText = extractUrlText(rootNode, packageName, screenHeightPx) ?: return false
        val normalized = urlText.trim().lowercase()
        return BLOCKED_URL_PATTERNS.any { normalized.contains(it) }
    }

    fun inspectForBlockedUrl(
        rootNode: AccessibilityNodeInfo?,
        packageName: String,
        screenHeightPx: Int,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        if (rootNode == null || !isBrowserPackage(packageName)) return null

        val urlText = extractUrlText(rootNode, packageName, screenHeightPx) ?: return null
        val normalized = urlText.trim().lowercase()
        val matched = BLOCKED_URL_PATTERNS.firstOrNull { normalized.contains(it) } ?: return null

        if (nowMs - lastTriggerMs < TRIGGER_DEBOUNCE_MS) {
            return null
        }
        lastTriggerMs = nowMs
        return matched
    }

    private fun extractUrlText(
        rootNode: AccessibilityNodeInfo,
        packageName: String,
        screenHeightPx: Int
    ): String? {
        val knownId = ADDRESS_BAR_IDS[packageName]
        if (knownId != null) {
            val nodes = rootNode.findAccessibilityNodeInfosByViewId(knownId)
            if (!nodes.isNullOrEmpty()) {
                for (node in nodes) {
                    val text = node.text?.toString()
                    if (!text.isNullOrBlank()) {
                        return text
                    }
                }
            }
        }

        // Fallback heuristic: inspect top-22% TextView / EditText nodes for URL-like strings.
        val topThreshold = (screenHeightPx * 0.22f).toInt().coerceAtLeast(250)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0
        val rect = Rect()

        while (queue.isNotEmpty() && visited < 120) {
            val node = queue.removeFirst()
            visited++
            val className = node.className?.toString() ?: ""
            if (className.endsWith("EditText") || className.endsWith("TextView")) {
                node.getBoundsInScreen(rect)
                if (rect.top in 0..topThreshold) {
                    val text = node.text?.toString()?.lowercase()
                    if (!text.isNullOrBlank() &&
                        (text.contains("instagram.com") ||
                            text.contains("youtube.com"))
                    ) {
                        return text
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }
}
