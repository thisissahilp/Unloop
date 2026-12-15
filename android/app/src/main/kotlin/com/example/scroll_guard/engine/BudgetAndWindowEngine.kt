package com.example.scroll_guard.engine

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

class BudgetAndWindowEngine(context: Context) {

    enum class FeedDecision {
        ALLOW,
        ALLOW_DM_INITIAL,
        BLOCK_SESSION_CAP,
        BLOCK_DAILY_CAP,
        BLOCK_COOLDOWN_ACTIVE
    }

    companion object {
        const val PREFS_NAME = "scroll_guard_prefs"
        const val STRICT_UNLOCK_PHRASE = "I choose intentional focus over mindless scrolling"
        const val MIN_STOP_THRESHOLD = 5
        private const val STRICT_UNLOCK_SESSION_MS = 5 * 60 * 1000L
        private const val SECONDS_PER_BLOCKED_REEL = 35
        private const val SECONDS_PER_JUST_BORED = 180

        val DEFAULT_ENABLED_APPS = linkedMapOf(
            "com.instagram.android" to true,
            "com.google.android.youtube" to true,
            "com.snapchat.android" to true,
            "browser_urls" to true
        )

        private const val KEY_ENABLED_APPS_JSON = "enabledAppsJson"
        private const val KEY_SESSION_CAP = "sessionCap"
        private const val KEY_DAILY_CAP = "dailyCap"
        private const val KEY_COOLDOWN_MINUTES = "cooldownMinutes"
        private const val KEY_GUILT_FREE_ENABLED = "guiltFreeEnabled"
        private const val KEY_GUILT_FREE_START = "guiltFreeStartMinutes"
        private const val KEY_GUILT_FREE_END = "guiltFreeEndMinutes"
        private const val KEY_INTENTIONALITY_ENABLED = "intentionalityPromptEnabled"
        private const val KEY_GREYSCALE_ENABLED = "greyscaleDimmerEnabled"
        private const val KEY_REPLACEMENT_PKG = "replacementPackage"
        private const val KEY_REPLACEMENT_NAME = "replacementAppName"
        private const val KEY_STRICT_MODE = "strictModeEnabled"
        private const val KEY_STRICT_COOLDOWN_MINS = "strictCooldownMinutes"
        private const val KEY_STRICT_PENDING_UNTIL = "strictPendingUnlockUntilMs"
        private const val KEY_PARTNER_PIN_HASH = "partnerPinHash"
        private const val KEY_STRICT_UNLOCK_EXPIRY = "strictUnlockSessionExpiryMs"

        private const val KEY_LAST_RESET_DATE = "lastResetDate"
        private const val KEY_SESSION_COUNT = "sessionCount"
        private const val KEY_DAILY_COUNT = "dailyCount"
        private const val KEY_REELS_BLOCKED_TODAY = "reelsBlockedToday"
        private const val KEY_TIME_SAVED_SECONDS = "timeSavedSeconds"
        private const val KEY_COOLDOWN_UNTIL_MS = "cooldownUntilMs"
        private const val KEY_DAILY_LOCKED = "isDailyLocked"
        private const val KEY_LAST_FEED_SEEN_MS = "lastFeedSeenMs"
        private const val KEY_LAST_UPDATED_MS = "lastUpdatedMs"
    }

    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Synchronized
    fun ensureDailyReset(nowMs: Long = System.currentTimeMillis()) {
        val today = dateFormat.format(Date(nowMs))
        val lastDate = prefs.getString(KEY_LAST_RESET_DATE, null)
        if (lastDate != today) {
            prefs.edit()
                .putString(KEY_LAST_RESET_DATE, today)
                .putInt(KEY_SESSION_COUNT, 0)
                .putInt(KEY_DAILY_COUNT, 0)
                .putInt(KEY_REELS_BLOCKED_TODAY, 0)
                .putInt(KEY_TIME_SAVED_SECONDS, 0)
                .putLong(KEY_COOLDOWN_UNTIL_MS, 0L)
                .putBoolean(KEY_DAILY_LOCKED, false)
                .putLong(KEY_LAST_UPDATED_MS, nowMs)
                .apply()
        }
    }

    fun getEnabledApps(): MutableMap<String, Boolean> {
        val result = LinkedHashMap(DEFAULT_ENABLED_APPS)
        val raw = prefs.getString(KEY_ENABLED_APPS_JSON, null) ?: return result
        return try {
            val json = JSONObject(raw)
            for (key in DEFAULT_ENABLED_APPS.keys) {
                if (json.has(key)) {
                    result[key] = json.getBoolean(key)
                }
            }
            result
        } catch (_: Exception) {
            result
        }
    }

    fun isAppEnabled(packageName: String): Boolean {
        val map = getEnabledApps()
        return map[packageName] ?: false
    }

    fun isBrowserUrlBlockingEnabled(): Boolean {
        return getEnabledApps()["browser_urls"] ?: true
    }

    fun isGuiltFreeActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!prefs.getBoolean(KEY_GUILT_FREE_ENABLED, false)) return false
        val start = prefs.getInt(KEY_GUILT_FREE_START, 1200)
        val end = prefs.getInt(KEY_GUILT_FREE_END, 1230)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (start <= end) {
            nowMinutes in start until end
        } else {
            // Overnight window, e.g., 22:00 -> 06:00
            nowMinutes >= start || nowMinutes < end
        }
    }

    fun isStrictModeEnabled(): Boolean = prefs.getBoolean(KEY_STRICT_MODE, false)

    fun isStrictUnlockActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        return nowMs < prefs.getLong(KEY_STRICT_UNLOCK_EXPIRY, 0L)
    }

    fun hasPartnerPin(): Boolean {
        return !prefs.getString(KEY_PARTNER_PIN_HASH, "").isNullOrEmpty()
    }

    fun isIntentionalityPromptEnabled(): Boolean {
        return prefs.getBoolean(KEY_INTENTIONALITY_ENABLED, true)
    }

    fun getReplacementPackage(): String = prefs.getString(KEY_REPLACEMENT_PKG, "") ?: ""
    fun getReplacementAppName(): String = prefs.getString(KEY_REPLACEMENT_NAME, "") ?: ""

    fun isFeedBlocked(nowMs: Long = System.currentTimeMillis()): Boolean {
        ensureDailyReset(nowMs)
        if (isGuiltFreeActive(nowMs)) return false
        val dailyLocked = prefs.getBoolean(KEY_DAILY_LOCKED, false)
        val cooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        return dailyLocked || nowMs < cooldownUntil
    }

    fun shouldShowGreyscale(nowMs: Long = System.currentTimeMillis()): Boolean {
        
        ensureDailyReset(nowMs)
        if (isGuiltFreeActive(nowMs)) return false
        if (!prefs.getBoolean(KEY_GREYSCALE_ENABLED, true)) return false
        val sessionCap = prefs.getInt(KEY_SESSION_CAP, MIN_STOP_THRESHOLD).coerceIn(MIN_STOP_THRESHOLD, 30)
        val dailyCap = prefs.getInt(KEY_DAILY_CAP, 20).coerceIn(MIN_STOP_THRESHOLD, 300)
        val sessionCount = prefs.getInt(KEY_SESSION_COUNT, 0)
        val dailyCount = prefs.getInt(KEY_DAILY_COUNT, 0)
        val sessionThreshold = ceil(sessionCap * 0.8).toInt()
        val dailyThreshold = ceil(dailyCap * 0.8).toInt()
        return sessionCount >= sessionThreshold ||
            dailyCount >= dailyThreshold ||
            isFeedBlocked(nowMs)
    }

    @Synchronized
    fun recordFeedInteraction(
        nowMs: Long = System.currentTimeMillis(),
        isDmInitialReel: Boolean = false
    ): FeedDecision {
        ensureDailyReset(nowMs)
        val cooldownMinutes = prefs.getInt(KEY_COOLDOWN_MINUTES, 30).coerceIn(5, 120)
        val cooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        val lastSeen = prefs.getLong(KEY_LAST_FEED_SEEN_MS, 0L)

        // Reset session count if user stayed away longer than cooldown and was not locked in cooldown.
        if (cooldownUntil == 0L && lastSeen > 0L && (nowMs - lastSeen) >= cooldownMinutes * 60_000L) {
            prefs.edit().putInt(KEY_SESSION_COUNT, 0).apply()
        } else if (cooldownUntil > 0L && nowMs >= cooldownUntil) {
            // Cooldown expired cleanly: reset session counter.
            prefs.edit()
                .putLong(KEY_COOLDOWN_UNTIL_MS, 0L)
                .putInt(KEY_SESSION_COUNT, 0)
                .apply()
        }

        prefs.edit().putLong(KEY_LAST_FEED_SEEN_MS, nowMs).apply()

        if (isGuiltFreeActive(nowMs)) {
            prefs.edit().putLong(KEY_LAST_UPDATED_MS, nowMs).apply()
            return FeedDecision.ALLOW
        }

        val dailyLocked = prefs.getBoolean(KEY_DAILY_LOCKED, false)
        val activeCooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        if (dailyLocked) {
            incrementBlockedStats(SECONDS_PER_BLOCKED_REEL, nowMs)
            return FeedDecision.BLOCK_DAILY_CAP
        }
        if (nowMs < activeCooldownUntil) {
            incrementBlockedStats(SECONDS_PER_BLOCKED_REEL, nowMs)
            return FeedDecision.BLOCK_COOLDOWN_ACTIVE
        }

        // Allow watching the initial Reel opened directly from a DM thread.
        if (isDmInitialReel) {
            prefs.edit().putLong(KEY_LAST_UPDATED_MS, nowMs).apply()
            return FeedDecision.ALLOW_DM_INITIAL
        }

        val sessionCap = prefs.getInt(KEY_SESSION_CAP, MIN_STOP_THRESHOLD).coerceIn(MIN_STOP_THRESHOLD, 30)
        val dailyCap = prefs.getInt(KEY_DAILY_CAP, 20).coerceIn(MIN_STOP_THRESHOLD, 300)
        val newSessionCount = prefs.getInt(KEY_SESSION_COUNT, 0) + 1
        val newDailyCount = prefs.getInt(KEY_DAILY_COUNT, 0) + 1

        val editor = prefs.edit()
            .putInt(KEY_SESSION_COUNT, newSessionCount)
            .putInt(KEY_DAILY_COUNT, newDailyCount)
            .putLong(KEY_LAST_UPDATED_MS, nowMs)

        if (newDailyCount >= dailyCap) {
            editor.putBoolean(KEY_DAILY_LOCKED, true)
            editor.putInt(KEY_REELS_BLOCKED_TODAY, prefs.getInt(KEY_REELS_BLOCKED_TODAY, 0) + 1)
            editor.putInt(KEY_TIME_SAVED_SECONDS, prefs.getInt(KEY_TIME_SAVED_SECONDS, 0) + SECONDS_PER_BLOCKED_REEL)
            editor.apply()
            return FeedDecision.BLOCK_DAILY_CAP
        }

        if (newSessionCount >= sessionCap) {
            editor.putLong(KEY_COOLDOWN_UNTIL_MS, nowMs + cooldownMinutes * 60_000L)
            editor.putInt(KEY_REELS_BLOCKED_TODAY, prefs.getInt(KEY_REELS_BLOCKED_TODAY, 0) + 1)
            editor.putInt(KEY_TIME_SAVED_SECONDS, prefs.getInt(KEY_TIME_SAVED_SECONDS, 0) + SECONDS_PER_BLOCKED_REEL)
            editor.apply()
            return FeedDecision.BLOCK_SESSION_CAP
        }

        editor.apply()
        return FeedDecision.ALLOW
    }

    @Synchronized
    fun recordBlockedBrowserUrl(nowMs: Long = System.currentTimeMillis()) {
        ensureDailyReset(nowMs)
        incrementBlockedStats(SECONDS_PER_BLOCKED_REEL, nowMs)
    }

    @Synchronized
    fun recordJustBoredAbort(nowMs: Long = System.currentTimeMillis()) {
        ensureDailyReset(nowMs)
        incrementBlockedStats(SECONDS_PER_JUST_BORED, nowMs)
    }

    private fun incrementBlockedStats(secondsSaved: Int, nowMs: Long) {
        prefs.edit()
            .putInt(KEY_REELS_BLOCKED_TODAY, prefs.getInt(KEY_REELS_BLOCKED_TODAY, 0) + 1)
            .putInt(KEY_TIME_SAVED_SECONDS, prefs.getInt(KEY_TIME_SAVED_SECONDS, 0) + secondsSaved)
            .putLong(KEY_LAST_UPDATED_MS, nowMs)
            .apply()
    }

    fun getConfigMap(): Map<String, Any> {
        return mapOf(
            "enabledApps" to getEnabledApps(),
            "sessionCap" to prefs.getInt(KEY_SESSION_CAP, MIN_STOP_THRESHOLD).coerceIn(MIN_STOP_THRESHOLD, 30),
            "dailyCap" to prefs.getInt(KEY_DAILY_CAP, 20).coerceIn(MIN_STOP_THRESHOLD, 300),
            "cooldownMinutes" to prefs.getInt(KEY_COOLDOWN_MINUTES, 30).coerceIn(5, 120),
            "guiltFreeEnabled" to prefs.getBoolean(KEY_GUILT_FREE_ENABLED, false),
            "guiltFreeStartMinutes" to prefs.getInt(KEY_GUILT_FREE_START, 1200),
            "guiltFreeEndMinutes" to prefs.getInt(KEY_GUILT_FREE_END, 1230),
            "intentionalityPromptEnabled" to prefs.getBoolean(KEY_INTENTIONALITY_ENABLED, true),
            "greyscaleDimmerEnabled" to prefs.getBoolean(KEY_GREYSCALE_ENABLED, true),
            "replacementPackage" to getReplacementPackage(),
            "replacementAppName" to getReplacementAppName(),
            "strictModeEnabled" to isStrictModeEnabled(),
            "strictCooldownMinutes" to prefs.getInt(KEY_STRICT_COOLDOWN_MINS, 15).coerceIn(15, 1440),
            "strictPendingUnlockUntilMs" to prefs.getLong(KEY_STRICT_PENDING_UNTIL, 0L),
            "hasPartnerPin" to hasPartnerPin()
        )
    }

    @Synchronized
    fun updateConfigMap(updates: Map<String, Any?>, nowMs: Long = System.currentTimeMillis()): Boolean {
        val strictActive = isStrictModeEnabled() && !isStrictUnlockActive(nowMs)
        if (strictActive && isLooseningChange(updates)) {
            return false
        }

        val editor = prefs.edit()

        (updates["enabledApps"] as? Map<*, *>)?.let { rawMap ->
            val current = getEnabledApps()
            for ((k, v) in rawMap) {
                val key = k as? String ?: continue
                val enabled = v as? Boolean ?: continue
                if (DEFAULT_ENABLED_APPS.containsKey(key)) {
                    current[key] = enabled
                }
            }
            val json = JSONObject()
            for ((k, v) in current) {
                json.put(k, v)
            }
            editor.putString(KEY_ENABLED_APPS_JSON, json.toString())
        }

        (updates["sessionCap"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_SESSION_CAP, it.coerceIn(MIN_STOP_THRESHOLD, 30))
        }
        (updates["dailyCap"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_DAILY_CAP, it.coerceIn(MIN_STOP_THRESHOLD, 300))
        }
        (updates["cooldownMinutes"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_COOLDOWN_MINUTES, it.coerceIn(5, 120))
        }
        (updates["guiltFreeEnabled"] as? Boolean)?.let {
            editor.putBoolean(KEY_GUILT_FREE_ENABLED, it)
        }
        (updates["guiltFreeStartMinutes"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_GUILT_FREE_START, it.coerceIn(0, 1439))
        }
        (updates["guiltFreeEndMinutes"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_GUILT_FREE_END, it.coerceIn(0, 1439))
        }
        (updates["intentionalityPromptEnabled"] as? Boolean)?.let {
            editor.putBoolean(KEY_INTENTIONALITY_ENABLED, it)
        }
        (updates["greyscaleDimmerEnabled"] as? Boolean)?.let {
            editor.putBoolean(KEY_GREYSCALE_ENABLED, it)
        }
        (updates["replacementPackage"] as? String)?.let {
            editor.putString(KEY_REPLACEMENT_PKG, it)
        }
        (updates["replacementAppName"] as? String)?.let {
            editor.putString(KEY_REPLACEMENT_NAME, it)
        }
        (updates["strictModeEnabled"] as? Boolean)?.let { enabled ->
            editor.putBoolean(KEY_STRICT_MODE, enabled)
            if (!enabled) {
                editor.putLong(KEY_STRICT_PENDING_UNTIL, 0L)
                editor.putLong(KEY_STRICT_UNLOCK_EXPIRY, 0L)
            }
        }
        (updates["strictCooldownMinutes"] as? Number)?.toInt()?.let {
            editor.putInt(KEY_STRICT_COOLDOWN_MINS, it.coerceIn(15, 1440))
        }

        editor.putLong(KEY_LAST_UPDATED_MS, nowMs)
        editor.apply()
        return true
    }

    private fun isLooseningChange(updates: Map<String, Any?>): Boolean {
        if (updates["strictModeEnabled"] == false) return true

        val currentSessionCap = prefs.getInt(KEY_SESSION_CAP, 5)
        (updates["sessionCap"] as? Number)?.toInt()?.let {
            if (it > currentSessionCap) return true
        }

        val currentDailyCap = prefs.getInt(KEY_DAILY_CAP, 20)
        (updates["dailyCap"] as? Number)?.toInt()?.let {
            if (it > currentDailyCap) return true
        }

        val currentCooldown = prefs.getInt(KEY_COOLDOWN_MINUTES, 30)
        (updates["cooldownMinutes"] as? Number)?.toInt()?.let {
            if (it < currentCooldown) return true
        }

        val currentStrictCooldown = prefs.getInt(KEY_STRICT_COOLDOWN_MINS, 15)
        (updates["strictCooldownMinutes"] as? Number)?.toInt()?.let {
            if (it < currentStrictCooldown) return true
        }

        val currentGuiltFree = prefs.getBoolean(KEY_GUILT_FREE_ENABLED, false)
        if (!currentGuiltFree && updates["guiltFreeEnabled"] == true) return true
        if (updates.containsKey("guiltFreeStartMinutes") || updates.containsKey("guiltFreeEndMinutes")) {
            val startOld = prefs.getInt(KEY_GUILT_FREE_START, 1200)
            val endOld = prefs.getInt(KEY_GUILT_FREE_END, 1230)
            val startNew = (updates["guiltFreeStartMinutes"] as? Number)?.toInt() ?: startOld
            val endNew = (updates["guiltFreeEndMinutes"] as? Number)?.toInt() ?: endOld
            if (startNew != startOld || endNew != endOld) return true
        }

        if (updates["intentionalityPromptEnabled"] == false) return true
        if (updates["greyscaleDimmerEnabled"] == false) return true

        (updates["enabledApps"] as? Map<*, *>)?.let { rawMap ->
            val currentApps = getEnabledApps()
            for ((k, v) in rawMap) {
                val key = k as? String ?: continue
                val newVal = v as? Boolean ?: continue
                if ((currentApps[key] == true) && !newVal) {
                    return true
                }
            }
        }
        return false
    }

    @Synchronized
    fun setPartnerPin(pin: String, currentPin: String?): Boolean {
        val existingHash = prefs.getString(KEY_PARTNER_PIN_HASH, "") ?: ""
        if (existingHash.isNotEmpty()) {
            if (currentPin.isNullOrEmpty() || sha256(currentPin) != existingHash) {
                return false
            }
        }
        if (pin.isEmpty()) {
            prefs.edit().remove(KEY_PARTNER_PIN_HASH).apply()
            return true
        }
        if (!pin.matches(Regex("^\\d{4,6}$"))) {
            return false
        }
        prefs.edit().putString(KEY_PARTNER_PIN_HASH, sha256(pin)).apply()
        return true
    }

    @Synchronized
    fun verifyPartnerPin(pin: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val existingHash = prefs.getString(KEY_PARTNER_PIN_HASH, "") ?: ""
        if (existingHash.isEmpty()) return false
        if (sha256(pin) != existingHash) return false
        grantTemporaryStrictUnlock(nowMs)
        return true
    }

    @Synchronized
    fun requestStrictUnlockWithTimer(nowMs: Long = System.currentTimeMillis()): Map<String, Any> {
        if (hasPartnerPin() && !isStrictUnlockActive(nowMs)) {
            return mapOf(
                "unlocked" to false,
                "pendingUntilMs" to 0L,
                "remainingSeconds" to 0
            )
        }
        val pendingUntil = prefs.getLong(KEY_STRICT_PENDING_UNTIL, 0L)
        if (pendingUntil == 0L) {
            val waitMs = prefs.getInt(KEY_STRICT_COOLDOWN_MINS, 15).coerceIn(15, 1440) * 60_000L
            val target = nowMs + waitMs
            prefs.edit().putLong(KEY_STRICT_PENDING_UNTIL, target).apply()
            return mapOf(
                "unlocked" to false,
                "pendingUntilMs" to target,
                "remainingSeconds" to (waitMs / 1000L).toInt()
            )
        }
        if (nowMs >= pendingUntil) {
            grantTemporaryStrictUnlock(nowMs)
            prefs.edit().putLong(KEY_STRICT_PENDING_UNTIL, 0L).apply()
            return mapOf(
                "unlocked" to true,
                "pendingUntilMs" to 0L,
                "remainingSeconds" to 0
            )
        }
        val remaining = ((pendingUntil - nowMs) / 1000L).toInt().coerceAtLeast(1)
        return mapOf(
            "unlocked" to false,
            "pendingUntilMs" to pendingUntil,
            "remainingSeconds" to remaining
        )
    }

    @Synchronized
    fun unlockStrictWithPhrase(phrase: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (hasPartnerPin()) return false
        if (phrase != STRICT_UNLOCK_PHRASE) return false
        grantTemporaryStrictUnlock(nowMs)
        return true
    }

    fun getStrictUnlockStatus(nowMs: Long = System.currentTimeMillis()): Map<String, Any> {
        val expiry = prefs.getLong(KEY_STRICT_UNLOCK_EXPIRY, 0L)
        val isUnlocked = nowMs < expiry
        val unlockRemaining = if (isUnlocked) ((expiry - nowMs) / 1000L).toInt() else 0
        val pendingUntil = prefs.getLong(KEY_STRICT_PENDING_UNTIL, 0L)
        val pendingRemaining = if (pendingUntil > nowMs) ((pendingUntil - nowMs) / 1000L).toInt() else 0
        return mapOf(
            "isUnlocked" to isUnlocked,
            "unlockRemainingSeconds" to unlockRemaining,
            "pendingUntilMs" to pendingUntil,
            "pendingRemainingSeconds" to pendingRemaining
        )
    }

    private fun grantTemporaryStrictUnlock(nowMs: Long) {
        prefs.edit()
            .putLong(KEY_STRICT_UNLOCK_EXPIRY, nowMs + STRICT_UNLOCK_SESSION_MS)
            .putLong(KEY_STRICT_PENDING_UNTIL, 0L)
            .apply()
    }

    data class LiveCounts(
        val sessionCount: Int,
        val sessionCap: Int,
        val dailyCount: Int,
        val dailyCap: Int
    )

    fun getLiveCounts(nowMs: Long = System.currentTimeMillis()): LiveCounts {
        ensureDailyReset(nowMs)
        return LiveCounts(
            sessionCount = prefs.getInt(KEY_SESSION_COUNT, 0),
            sessionCap = prefs.getInt(KEY_SESSION_CAP, MIN_STOP_THRESHOLD).coerceIn(MIN_STOP_THRESHOLD, 30),
            dailyCount = prefs.getInt(KEY_DAILY_COUNT, 0),
            dailyCap = prefs.getInt(KEY_DAILY_CAP, 20).coerceIn(MIN_STOP_THRESHOLD, 300)
        )
    }

    fun getDashboardStatsMap(
        shortVideoMinutesToday: Int,
        productiveMinutesToday: Int,
        focusScore: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, Any> {
        ensureDailyReset(nowMs)
        val sessionCap = prefs.getInt(KEY_SESSION_CAP, MIN_STOP_THRESHOLD).coerceIn(MIN_STOP_THRESHOLD, 30)
        val dailyCap = prefs.getInt(KEY_DAILY_CAP, 20).coerceIn(MIN_STOP_THRESHOLD, 300)
        val sessionCount = prefs.getInt(KEY_SESSION_COUNT, 0)
        val dailyCount = prefs.getInt(KEY_DAILY_COUNT, 0)
        val reelsBlockedToday = prefs.getInt(KEY_REELS_BLOCKED_TODAY, 0)
        val timeSavedSeconds = prefs.getInt(KEY_TIME_SAVED_SECONDS, 0)
        val cooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL_MS, 0L)
        val isGuiltFree = isGuiltFreeActive(nowMs)
        val isInCooldown = !isGuiltFree && nowMs < cooldownUntil
        val cooldownRemainingSeconds = if (isInCooldown) ((cooldownUntil - nowMs) / 1000L).toInt() else 0
        val isDailyLocked = prefs.getBoolean(KEY_DAILY_LOCKED, false)

        return mapOf(
            "focusScore" to focusScore,
            "sessionCount" to sessionCount,
            "sessionCap" to sessionCap,
            "dailyCount" to dailyCount,
            "dailyCap" to dailyCap,
            "reelsBlockedToday" to reelsBlockedToday,
            "timeSavedSeconds" to timeSavedSeconds,
            "isInCooldown" to isInCooldown,
            "cooldownRemainingSeconds" to cooldownRemainingSeconds,
            "isDailyLocked" to isDailyLocked,
            "isGuiltFreeActive" to isGuiltFree,
            "isGreyscaleActive" to shouldShowGreyscale(nowMs),
            "shortVideoMinutesToday" to shortVideoMinutesToday,
            "productiveMinutesToday" to productiveMinutesToday,
            "milestone10Reached" to (dailyCount >= 10),
            "milestone20Reached" to (dailyCount >= 20),
            "minStopThreshold" to MIN_STOP_THRESHOLD,
            "lastUpdatedMs" to prefs.getLong(KEY_LAST_UPDATED_MS, nowMs)
        )
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
