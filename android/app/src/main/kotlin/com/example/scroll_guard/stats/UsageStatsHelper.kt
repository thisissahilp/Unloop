package com.example.scroll_guard.stats

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar
import kotlin.math.min
import kotlin.math.roundToInt

class UsageStatsHelper(private val context: Context) {

    data class UsageSummary(
        val shortVideoMinutesToday: Int,
        val productiveMinutesToday: Int,
        val focusScore: Int
    )

    companion object {
        private val SHORT_VIDEO_PACKAGES = setOf(
            "com.instagram.android",
            "com.google.android.youtube",
            "com.snapchat.android"
        )

        private val DEFAULT_PRODUCTIVE_PACKAGES = setOf(
            "com.amazon.kindle",
            "notion.id",
            "com.ichi2.anki",
            "md.obsidian",
            "com.duolingo",
            "com.google.android.apps.docs",
            "com.adobe.reader",
            "com.microsoft.office.onenote"
        )
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun computeDailySummary(
        dailyReelsCount: Int,
        reelsBlockedToday: Int,
        replacementPackage: String
    ): UsageSummary {
        var shortVideoMs = 0L
        var productiveMs = 0L

        if (hasUsageStatsPermission()) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            if (usm != null) {
                val now = System.currentTimeMillis()
                val cal = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val statsList = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    cal.timeInMillis,
                    now
                )
                if (statsList != null) {
                    for (stat in statsList) {
                        val pkg = stat.packageName ?: continue
                        val fgMs = stat.totalTimeInForeground
                        if (SHORT_VIDEO_PACKAGES.contains(pkg)) {
                            shortVideoMs += fgMs
                        } else if (pkg == replacementPackage || DEFAULT_PRODUCTIVE_PACKAGES.contains(pkg)) {
                            productiveMs += fgMs
                        }
                    }
                }
            }
        }

        val shortVideoMins = (shortVideoMs / 60_000L).toInt()
        val productiveMins = (productiveMs / 60_000L).toInt()

        // Focus Score (0..100):
        // Starts at 100; penalizes excess short-video minutes above 5m (-1.5/min) and daily reels (-1.5/reel);
        // rewards blocked reels (+2 each up to +15) and productive app usage (+0.5/min up to +15).
        val excessMinutesPenalty = ((shortVideoMins - 5).coerceAtLeast(0)) * 1.5
        val reelCountPenalty = dailyReelsCount * 1.5
        val blockBonus = min(15.0, reelsBlockedToday * 2.0)
        val productiveBonus = min(15.0, productiveMins * 0.5)

        val rawScore = 100.0 - excessMinutesPenalty - reelCountPenalty + blockBonus + productiveBonus
        val focusScore = rawScore.roundToInt().coerceIn(0, 100)

        return UsageSummary(
            shortVideoMinutesToday = shortVideoMins,
            productiveMinutesToday = productiveMins,
            focusScore = focusScore
        )
    }
}
