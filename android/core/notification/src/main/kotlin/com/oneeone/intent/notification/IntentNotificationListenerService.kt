package com.oneeone.intent.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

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
}

object NotificationEventBus {
    private val mutableEvents = MutableSharedFlow<NotificationEnvelope>(extraBufferCapacity = 64)
    private val mutableConnectionEvents = MutableSharedFlow<Boolean>(replay = 1, extraBufferCapacity = 1)

    val events: SharedFlow<NotificationEnvelope> = mutableEvents.asSharedFlow()
    val connectionEvents: SharedFlow<Boolean> = mutableConnectionEvents.asSharedFlow()

    fun publish(envelope: NotificationEnvelope) {
        mutableEvents.tryEmit(envelope)
    }

    fun setConnected(connected: Boolean) {
        mutableConnectionEvents.tryEmit(connected)
    }
}
