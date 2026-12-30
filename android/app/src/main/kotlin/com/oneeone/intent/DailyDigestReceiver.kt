package com.oneeone.intent

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The alarm carries no account data. Resolve the active account when the broadcast arrives. */
class DailyDigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as IntentApplication
        if (!app.getSharedPreferences("intent_user", Context.MODE_PRIVATE).getBoolean("daily_digest", true)) return
        val model = app.mainViewModel()
        model.bootstrap()
        val pending = goAsync()
        model.refreshDailyDigest().invokeOnCompletion { pending.finish() }
    }

    companion object {
        fun schedule(context: Context, triggerAtMillis: Long?) {
            val alarms = context.getSystemService(AlarmManager::class.java) ?: return
            val operation = PendingIntent.getBroadcast(
                context, 0, Intent(context, DailyDigestReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            if (triggerAtMillis == null) {
                alarms.cancel(operation)
            } else {
                // One local wall-clock occurrence at a time, without requiring exact-alarm access.
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
            }
        }
    }
}
