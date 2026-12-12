package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.SensitiveSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeNotificationSourceTest {
    @Test
    fun `all supported scenarios generate valid envelopes`() {
        val envelopes = FakeNotificationScenario.entries.mapIndexed { index, scenario ->
            FakeNotificationSource.create(scenario, sequence = index.toLong(), now = FIXED_TIME)
        }

        assertEquals(FakeNotificationScenario.entries.size, envelopes.size)
        assertTrue(envelopes.all { it.eventId.isNotBlank() })
        assertTrue(envelopes.all { it.notificationKey.isNotBlank() })
        assertTrue(envelopes.all { it.packageName.isNotBlank() })
        assertTrue(envelopes.all { it.postedAtEpochMillis == FIXED_TIME })
    }

    @Test
    fun `generated envelopes stay within the shared contract limits`() {
        val envelopes = FakeNotificationScenario.entries.mapIndexed { index, scenario ->
            FakeNotificationSource.create(scenario, sequence = index.toLong(), now = FIXED_TIME)
        }

        assertTrue(envelopes.all { it.eventId.length in 1..64 })
        assertTrue(envelopes.all { it.notificationKey.length in 1..256 })
        assertTrue(envelopes.all { it.notificationKey.startsWith("fake|") })
        assertTrue(envelopes.all { it.packageName.length in 1..200 })
        assertTrue(envelopes.all { it.channelId == null || it.channelId!!.length <= 100 })
        assertTrue(envelopes.all { it.postedAtEpochMillis >= 0 })
        assertTrue(envelopes.all { it.title.length <= 120 })
        assertTrue(envelopes.all { it.content.length <= 1000 })
        assertTrue(envelopes.all { it.sensitiveSignals.distinct().size == it.sensitiveSignals.size })
    }

    @Test
    fun `otp scenario carries category and sensitive signal`() {
        val envelope = create(FakeNotificationScenario.OTP)

        assertEquals(NotificationCategory.OTP, envelope.categoryHint)
        assertTrue(SensitiveSignal.OTP in envelope.sensitiveSignals)
        assertTrue(envelope.content.contains("[OTP]"))
    }

    @Test
    fun `finance scenario carries protected sensitive signals`() {
        val envelope = create(FakeNotificationScenario.FINANCE)

        assertEquals(NotificationCategory.FINANCE, envelope.categoryHint)
        assertTrue(SensitiveSignal.AMOUNT in envelope.sensitiveSignals)
        assertTrue(SensitiveSignal.BANK_CARD in envelope.sensitiveSignals)
        assertFalse(envelope.content.any(Char::isDigit))
    }

    @Test
    fun `missing fields scenario remains constructible`() {
        val envelope = create(FakeNotificationScenario.MISSING_FIELDS)

        assertTrue(envelope.title.isBlank())
        assertTrue(envelope.content.isBlank())
        assertEquals(NotificationCategory.UNKNOWN, envelope.categoryHint)
        assertNull(envelope.channelId)
    }

    @Test
    fun `same inputs produce the same envelope`() {
        val overrides = FakeNotificationOverrides(
            packageName = "com.example.custom",
            title = "自定义标题",
            content = "自定义内容",
            postedAtEpochMillis = FIXED_TIME + 100,
        )

        val first = FakeNotificationSource.create(
            FakeNotificationScenario.LOGISTICS,
            sequence = 42,
            now = FIXED_TIME,
            overrides = overrides,
        )
        val second = FakeNotificationSource.create(
            FakeNotificationScenario.LOGISTICS,
            sequence = 42,
            now = FIXED_TIME,
            overrides = overrides,
        )

        assertEquals(first, second)
        assertEquals("com.example.custom", first.packageName)
        assertEquals(FIXED_TIME + 100, first.postedAtEpochMillis)
    }

    @Test
    fun `tester publishes unique notifications to its sink`() {
        val received = mutableListOf<NotificationEnvelope>()
        val tester = FakeNotificationTester(
            sink = received::add,
            clock = { FIXED_TIME },
            startSequence = 10,
        )

        val first = tester.send(FakeNotificationScenario.PROMOTION)
        val second = tester.send(FakeNotificationScenario.PROMOTION)

        assertEquals(listOf(first, second), received)
        assertNotEquals(first.eventId, second.eventId)
        assertNotEquals(first.notificationKey, second.notificationKey)
        assertEquals("fake-promotion-11", first.eventId)
        assertEquals("fake-promotion-12", second.eventId)
    }

    @Test
    fun `batch generation keeps requested order`() {
        val tester = FakeNotificationTester(sink = {}, clock = { FIXED_TIME })
        val requested = listOf(
            FakeNotificationScenario.HUMAN_MESSAGE,
            FakeNotificationScenario.LOGISTICS,
            FakeNotificationScenario.OTP,
        )

        val generated = tester.sendAll(requested)

        assertEquals(
            listOf(
                NotificationCategory.HUMAN_MESSAGE,
                NotificationCategory.LOGISTICS,
                NotificationCategory.OTP,
            ),
            generated.map(NotificationEnvelope::categoryHint),
        )
    }

    @Test
    fun `legacy samples remain stable for the existing fake inbox`() {
        val samples = FakeNotificationSource.samples(FIXED_TIME)

        assertEquals(listOf("fake-logistics", "fake-promotion", "fake-message"), samples.map { it.eventId })
        assertEquals(listOf(FIXED_TIME, FIXED_TIME - 1_000, FIXED_TIME - 2_000), samples.map { it.postedAtEpochMillis })
    }

    private fun create(scenario: FakeNotificationScenario): NotificationEnvelope =
        FakeNotificationSource.create(scenario, sequence = 1, now = FIXED_TIME)

    private companion object {
        const val FIXED_TIME = 1_764_561_600_000L
    }
}
