package com.oneeone.intent.notification

import android.content.Context

/** User opt-in shared by the listener service and the app, including after process restart. */
class NotificationProtectionPreference(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("intent_user", Context.MODE_PRIVATE)

    val enabled: Boolean get() = prefs.getBoolean("protection", false)

    fun accepts(postedAtEpochMillis: Long): Boolean =
        enabled && postedAtEpochMillis >= prefs.getLong("protection_enabled_since", 0L)

    fun setEnabled(enabled: Boolean) {
        if (this.enabled == enabled) return
        prefs.edit().putBoolean("protection", enabled).apply {
            if (enabled) putLong("protection_enabled_since", System.currentTimeMillis())
            else remove("protection_enabled_since")
        }.apply()
    }
}
