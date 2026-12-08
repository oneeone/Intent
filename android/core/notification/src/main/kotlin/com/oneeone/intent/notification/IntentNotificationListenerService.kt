package com.oneeone.intent.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class IntentNotificationListenerService : NotificationListenerService() {
    private val mapper = NotificationMapper()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        NotificationEventBus.publish(mapper.map(sbn))
    }

    override fun onListenerConnected() {
        NotificationEventBus.setConnected(true)
    }

    override fun onListenerDisconnected() {
        NotificationEventBus.setConnected(false)
    }

    override fun onDestroy() {
        NotificationEventBus.setConnected(false)
        super.onDestroy()
    }
}

object NotificationEventBus {
    private val mutableEvents = MutableSharedFlow<NotificationEnvelope>(extraBufferCapacity = 64)
    private val mutableConnectionState = MutableStateFlow(false)

    val events: SharedFlow<NotificationEnvelope> = mutableEvents.asSharedFlow()
    val connectionState: StateFlow<Boolean> = mutableConnectionState.asStateFlow()

    @Deprecated("Use connectionState so callers can read the current value")
    val connectionEvents: StateFlow<Boolean> = connectionState

    fun publish(envelope: NotificationEnvelope) {
        mutableEvents.tryEmit(envelope)
    }

    fun setConnected(connected: Boolean) {
        mutableConnectionState.value = connected
    }
}
