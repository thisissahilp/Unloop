package com.example.scroll_guard

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import com.example.scroll_guard.admin.ScrollGuardDeviceAdminReceiver
import com.example.scroll_guard.detectors.FeedDetector
import com.example.scroll_guard.engine.BudgetAndWindowEngine
import com.example.scroll_guard.service.ScrollGuardAccessibilityService
import com.example.scroll_guard.stats.UsageStatsHelper
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {

    companion object {
        private const val METHOD_CHANNEL = "com.example.scroll_guard/native"
        private const val EVENT_CHANNEL = "com.example.scroll_guard/events"

        private val RECOMMENDED_PRODUCTIVE_PACKAGES = setOf(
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

    private lateinit var engine: BudgetAndWindowEngine
    private lateinit var usageStatsHelper: UsageStatsHelper
    private var eventSink: EventChannel.EventSink? = null

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread {
            eventSink?.success(buildDashboardStats())
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        engine = BudgetAndWindowEngine(this)
        usageStatsHelper = UsageStatsHelper(this)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "getPermissionsStatus" -> result.success(getPermissionsStatus())
                    "openPermissionSettings" -> {
                        val type = call.argument<String>("type") ?: ""
                        result.success(openPermissionSettings(type))
                    }
                    "disableDeviceAdmin" -> result.success(disableDeviceAdmin())
                    "getConfig" -> result.success(engine.getConfigMap())
                    "updateConfig" -> {
                        @Suppress("UNCHECKED_CAST")
                        val args = call.arguments as? Map<String, Any?> ?: emptyMap()
                        val ok = engine.updateConfigMap(args)
                        if (ok) {
                            eventSink?.success(buildDashboardStats())
                        }
                        result.success(ok)
                    }
                    "getDashboardStats" -> result.success(buildDashboardStats())
                    "getInstalledReplacementApps" -> result.success(getInstalledReplacementApps())
                    "launchReplacementApp" -> {
                        val pkg = call.argument<String>("packageName")
                        result.success(launchReplacementApp(pkg))
                    }
                    "setPartnerPin" -> {
                        val pin = call.argument<String>("pin") ?: ""
                        val currentPin = call.argument<String>("currentPin")
                        result.success(engine.setPartnerPin(pin, currentPin))
                    }
                    "verifyPartnerPin" -> {
                        val pin = call.argument<String>("pin") ?: ""
                        result.success(engine.verifyPartnerPin(pin))
                    }
                    "requestStrictUnlockWithTimer" -> result.success(engine.requestStrictUnlockWithTimer())
                    "unlockStrictWithPhrase" -> {
                        val phrase = call.argument<String>("phrase") ?: ""
                        result.success(engine.unlockStrictWithPhrase(phrase))
                    }
                    "getStrictUnlockStatus" -> result.success(engine.getStrictUnlockStatus())
                    else -> result.notImplemented()
                }
            }

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    eventSink = events
                    engine.prefs.registerOnSharedPreferenceChangeListener(prefsListener)
                    events?.success(buildDashboardStats())
                }

                override fun onCancel(arguments: Any?) {
                    engine.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
                    eventSink = null
                }
            })
    }

    override fun onDestroy() {
        if (::engine.isInitialized) {
            engine.prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
        eventSink = null
        super.onDestroy()
    }

    private fun buildDashboardStats(): Map<String, Any> {
        engine.ensureDailyReset()
        val dailyCount = engine.prefs.getInt("dailyCount", 0)
        val blockedCount = engine.prefs.getInt("reelsBlockedToday", 0)
        val summary = usageStatsHelper.computeDailySummary(
            dailyReelsCount = dailyCount,
            reelsBlockedToday = blockedCount,
            replacementPackage = engine.getReplacementPackage()
        )
        return engine.getDashboardStatsMap(
            shortVideoMinutesToday = summary.shortVideoMinutesToday,
            productiveMinutesToday = summary.productiveMinutesToday,
            focusScore = summary.focusScore
        )
    }

    private fun getPermissionsStatus(): Map<String, Boolean> {
        return mapOf(
            "accessibility" to isAccessibilityServiceEnabled(),
            "overlay" to Settings.canDrawOverlays(this),
            "usageStats" to usageStatsHelper.hasUsageStatsPermission(),
            "batteryOptimization" to isIgnoringBatteryOptimizations(),
            "deviceAdmin" to isDeviceAdminActive()
        )
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expectedComponent = ComponentName(this, ScrollGuardAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) {
                return true
            }
        }
        return false
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun isDeviceAdminActive(): Boolean {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ScrollGuardDeviceAdminReceiver.getComponentName(this))
    }

    private fun openPermissionSettings(type: String): Boolean {
        return try {
            val intent = when (type) {
                "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                "overlay" -> Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                "usageStats" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                "batteryOptimization" -> Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
                "deviceAdmin" -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(
                        DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                        ScrollGuardDeviceAdminReceiver.getComponentName(this@MainActivity)
                    )
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        getString(R.string.device_admin_description)
                    )
                }
                else -> return false
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun disableDeviceAdmin(): Boolean {
        if (engine.isStrictModeEnabled() && !engine.isStrictUnlockActive()) {
            return false
        }
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ScrollGuardDeviceAdminReceiver.getComponentName(this)
        if (dpm.isAdminActive(admin)) {
            dpm.removeActiveAdmin(admin)
        }
        return true
    }

    private fun getInstalledReplacementApps(): List<Map<String, String>> {
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val recommended = mutableListOf<Map<String, String>>()
        val others = mutableListOf<Map<String, String>>()

        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == packageName || FeedDetector.TRACKED_FEED_PACKAGES.contains(pkg)) continue
            if (!seen.add(pkg)) continue

            val label = info.loadLabel(packageManager)?.toString()?.trim() ?: pkg
            val entry = mapOf("packageName" to pkg, "appName" to label)
            if (RECOMMENDED_PRODUCTIVE_PACKAGES.contains(pkg)) {
                recommended.add(entry)
            } else {
                others.add(entry)
            }
        }

        recommended.sortBy { it["appName"]?.lowercase() }
        others.sortBy { it["appName"]?.lowercase() }
        return recommended + others
    }

    private fun launchReplacementApp(packageNameArg: String?): Boolean {
        val target = if (!packageNameArg.isNullOrBlank()) {
            packageNameArg
        } else {
            engine.getReplacementPackage()
        }
        if (target.isBlank()) return false
        val intent = packageManager.getLaunchIntentForPackage(target) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }
}
