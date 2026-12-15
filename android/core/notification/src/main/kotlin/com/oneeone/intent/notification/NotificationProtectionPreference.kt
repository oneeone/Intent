package com.oneeone.intent.notification

import android.content.Context

/** User opt-in shared by the listener service and the app, including after process restart. */
class NotificationProtectionPreference(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("intent_user", Context.MODE_PRIVATE)

    val enabled: Boolean get() = prefs.getBoolean("protection", false)

    fun setEnabled(enabled: Boolean) {
        if (this.enabled != enabled) prefs.edit().putBoolean("protection", enabled).apply()
    }
}
