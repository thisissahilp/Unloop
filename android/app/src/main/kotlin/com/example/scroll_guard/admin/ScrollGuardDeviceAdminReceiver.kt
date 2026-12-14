package com.example.scroll_guard.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.example.scroll_guard.engine.BudgetAndWindowEngine

class ScrollGuardDeviceAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, ScrollGuardDeviceAdminReceiver::class.java)
        }
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val engine = BudgetAndWindowEngine(context)
        return if (engine.isStrictModeEnabled() && !engine.isStrictUnlockActive()) {
            "Unloop Strict Mode is active. Complete your waiting cooldown or Accountability PIN unlock inside Unloop before disabling uninstall protection."
        } else {
            "Uninstall protection will be disabled for Unloop."
        }
    }
}
