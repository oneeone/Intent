package com.oneeone.intent.notification

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

    fun observeAccessChanges(): Flow<Boolean> = callbackFlow {
        val resolver = appContext.contentResolver
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(isAccessGranted())
            }
        }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor("enabled_notification_listeners"),
            false,
            observer,
        )
        trySend(isAccessGranted())
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    fun requestReconnect() {
        val status = currentStatus()
        if (status.accessGranted && !status.listenerConnected) {
            NotificationListenerService.requestRebind(
                ComponentName(appContext, IntentNotificationListenerService::class.java),
            )
        }
    }

    fun notificationAccessSettingsIntent(): Intent = Intent(
        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

internal fun hasNotificationAccess(
    packageName: String,
    enabledPackages: Set<String>,
): Boolean = packageName.isNotBlank() && packageName in enabledPackages
