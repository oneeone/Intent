package com.oneeone.intent.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

class IntentNotificationListenerService : NotificationListenerService() {
    private val access by lazy { NotificationAccessController(this) }
    private val protection by lazy { NotificationProtectionPreference(this) }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!access.isAccessGranted()) {
            protection.setEnabled(false)
            NotificationEventBus.discardPending()
            return
        }
        if (sbn.packageName == packageName ||
            !protection.accepts(sbn.postTime) ||
            !NotificationEventBus.connectionState.value
        ) return
        NotificationEventBus.publishPosted(sbn)
    }

    override fun onListenerConnected() {
        NotificationEventBus.setConnected(true)
    }

    override fun onListenerDisconnected() {
        markDisconnected()
    }

    override fun onDestroy() {
        markDisconnected()
        super.onDestroy()
    }

    private fun markDisconnected() {
        if (!access.isAccessGranted()) protection.setEnabled(false)
        NotificationEventBus.setConnected(false)
    }
}

object NotificationEventBus {
    // 监听服务可能先于界面和 ViewModel 启动；Channel 会保留订阅建立前到达的事件，
    // 避免 SharedFlow(replay=0) 在没有订阅者时直接丢弃真实通知。
    private val eventChannel = Channel<NotificationEnvelope>(capacity = EVENT_BUFFER_CAPACITY)
    private val mutableConnectionState = MutableStateFlow(false)

    val events: Flow<NotificationEnvelope> = eventChannel.receiveAsFlow()
    val connectionState: StateFlow<Boolean> = mutableConnectionState.asStateFlow()

    @Deprecated("Use connectionState so callers can read the current value")
    val connectionEvents: StateFlow<Boolean> = connectionState

    private val mapper = NotificationMapper()

    fun publishPosted(sbn: StatusBarNotification): Boolean {
        // Only the children carry user notifications. A blank child still needs safety protection.
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        return publish(mapper.map(sbn))
    }

    fun publish(envelope: NotificationEnvelope): Boolean = eventChannel.trySend(envelope).isSuccess

    fun setConnected(connected: Boolean) {
        mutableConnectionState.value = connected
        if (!connected) discardPending()
    }

    fun discardPending() {
        while (eventChannel.tryReceive().isSuccess) {
            // Discard events buffered before a pause or disconnect.
        }
    }

    private const val EVENT_BUFFER_CAPACITY = 64
}
