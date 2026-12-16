package com.oneeone.intent.notification

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class NotificationListenerStatus(
    val accessGranted: Boolean,
    val listenerConnected: Boolean,
) {
    val ready: Boolean get() = accessGranted && listenerConnected
}

class NotificationAccessController(
    context: Context,
    private val enabledListenerPackages: (Context) -> Set<String> =
        { currentContext -> NotificationManagerCompat.getEnabledListenerPackages(currentContext) },
) {
    private val appContext = context.applicationContext

    fun isAccessGranted(): Boolean = hasNotificationAccess(
        packageName = appContext.packageName,
        enabledPackages = enabledListenerPackages(appContext),
    )

    fun currentStatus(): NotificationListenerStatus = NotificationListenerStatus(
        accessGranted = isAccessGranted(),
        listenerConnected = NotificationEventBus.connectionState.value,
    )

    fun notificationAccessSettingsIntent(): Intent = Intent(
        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

internal fun hasNotificationAccess(
    packageName: String,
    enabledPackages: Set<String>,
): Boolean = packageName.isNotBlank() && packageName in enabledPackages
