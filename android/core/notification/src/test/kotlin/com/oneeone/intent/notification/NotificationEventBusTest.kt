package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEventBusTest {
    @Test
    fun `event published before collector is retained`() = runTest {
        val envelope = NotificationEnvelope(
            eventId = "evt-before-collector",
            notificationKey = "android|com.example|1",
            packageName = "com.example",
            postedAtEpochMillis = 1_000,
            title = "物流更新",
            content = "包裹已到达",
            categoryHint = NotificationCategory.LOGISTICS,
        )

        assertTrue(NotificationEventBus.publish(envelope))

        assertEquals(envelope, NotificationEventBus.events.first())
    }
}
