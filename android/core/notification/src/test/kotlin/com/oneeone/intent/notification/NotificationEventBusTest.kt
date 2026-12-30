package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEventBusTest {
    private val envelope = NotificationEnvelope(
        eventId = "evt-before-collector",
        notificationKey = "android|com.example|1",
        packageName = "com.example",
        postedAtEpochMillis = 1_000,
        title = "物流更新",
        content = "包裹已到达",
        categoryHint = NotificationCategory.LOGISTICS,
    )

    @Test
    fun `event published before collector is retained`() = runTest {
        assertTrue(NotificationEventBus.publish(envelope))

        assertEquals(envelope, NotificationEventBus.events.first())
    }

    @Test
    fun `disconnect discards previous callbacks before accepting new ones`() = runTest {
        try {
            NotificationEventBus.setConnected(true)
            assertTrue(NotificationEventBus.publish(envelope))
            NotificationEventBus.setConnected(false)

            NotificationEventBus.setConnected(true)
            val fresh = envelope.copy(eventId = "evt-after-reconnect")
            assertTrue(NotificationEventBus.publish(fresh))
            assertEquals(fresh, NotificationEventBus.events.first())
        } finally {
            NotificationEventBus.setConnected(false)
        }
    }
}
