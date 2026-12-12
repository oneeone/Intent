package com.oneeone.intent.processing

import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.SensitiveSignal
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIngressProcessorTest {
    private val promotionRule = Rule(
        id = "promotion",
        name = "促销收纳",
        categories = setOf(NotificationCategory.PROMOTION),
        action = DecisionAction.ARCHIVE,
        priority = 60,
    )

    @Test
    fun `real envelope goes through rule engine and is saved`() = runTest {
        val repository = InMemoryNotificationRepository()
        val processor = NotificationIngressProcessor(repository, rulesProvider = { listOf(promotionRule) })

        val result = processor.process(envelope())

        assertTrue(result is IngressProcessingResult.Processed)
        val saved = repository.observeRecords().first().single()
        assertEquals(DecisionAction.ARCHIVE, saved.decision.action)
        assertEquals("promotion", saved.decision.matchedRuleId)
        assertEquals(saved.envelope.eventId, saved.decision.eventId)
    }

    @Test
    fun `safety guard protects otp even when local rule would archive`() = runTest {
        val repository = InMemoryNotificationRepository()
        val unsafeRule = promotionRule.copy(
            id = "unsafe-otp",
            categories = setOf(NotificationCategory.OTP),
        )
        val processor = NotificationIngressProcessor(repository, rulesProvider = { listOf(unsafeRule) })

        processor.process(
            envelope(
                category = NotificationCategory.OTP,
                sensitiveSignals = setOf(SensitiveSignal.OTP),
            ),
        )

        val decision = repository.observeRecords().first().single().decision
        assertEquals(DecisionAction.PROTECT, decision.action)
        assertEquals("OTP_PROTECTED", decision.reasonCode)
    }

    @Test
    fun `same notification key is decided and saved only once`() = runTest {
        val repository = InMemoryNotificationRepository()
        var decisionCalls = 0
        val processor = NotificationIngressProcessor(
            notificationRepository = repository,
            rulesProvider = { listOf(promotionRule) },
            decide = { envelope, rules ->
                decisionCalls += 1
                com.oneeone.intent.rule.RuleEngine().decide(envelope, rules)
            },
        )

        val first = processor.process(envelope(eventId = "evt-1", notificationKey = "android|app|7"))
        val duplicate = processor.process(envelope(eventId = "evt-2", notificationKey = "android|app|7"))

        assertTrue(first is IngressProcessingResult.Processed)
        assertEquals(IngressProcessingResult.Duplicate("android|app|7"), duplicate)
        assertEquals(1, decisionCalls)
        assertEquals("evt-1", repository.observeRecords().first().single().envelope.eventId)
    }

    @Test
    fun `concurrent duplicate callbacks do not pass the deduplication gate`() = runTest {
        val repository = InMemoryNotificationRepository()
        var decisionCalls = 0
        val processor = NotificationIngressProcessor(
            notificationRepository = repository,
            rulesProvider = { listOf(promotionRule) },
            decide = { envelope, rules ->
                decisionCalls += 1
                com.oneeone.intent.rule.RuleEngine().decide(envelope, rules)
            },
        )
        val event = envelope(notificationKey = "android|app|concurrent")

        val results = List(8) { async { processor.process(event) } }.awaitAll()

        assertEquals(1, results.count { it is IngressProcessingResult.Processed })
        assertEquals(7, results.count { it is IngressProcessingResult.Duplicate })
        assertEquals(1, decisionCalls)
        assertEquals(1, repository.observeRecords().first().size)
    }

    @Test
    fun `failed save releases key so next callback can retry`() = runTest {
        val repository = FailOnceNotificationRepository()
        val processor = NotificationIngressProcessor(repository, rulesProvider = { listOf(promotionRule) })
        val event = envelope(notificationKey = "android|app|retry")

        val firstFailure = runCatching { processor.process(event) }.exceptionOrNull()
        val retry = processor.process(event)

        assertTrue(firstFailure is IllegalStateException)
        assertTrue(retry is IngressProcessingResult.Processed)
        assertEquals(1, repository.observeRecords().first().size)
    }

    private fun envelope(
        eventId: String = "evt-promotion",
        notificationKey: String = "android|app|promotion",
        category: NotificationCategory = NotificationCategory.PROMOTION,
        sensitiveSignals: Set<SensitiveSignal> = emptySet(),
    ) = NotificationEnvelope(
        eventId = eventId,
        notificationKey = notificationKey,
        packageName = "com.example.app",
        postedAtEpochMillis = 1_000,
        title = "限时优惠",
        content = "促销活动开始了",
        categoryHint = category,
        sensitiveSignals = sensitiveSignals,
    )

    private class FailOnceNotificationRepository : NotificationRepository {
        private val records = MutableStateFlow<List<NotificationRecord>>(emptyList())
        private var shouldFail = true

        override fun observeRecords(): Flow<List<NotificationRecord>> = records

        override suspend fun getByEventId(eventId: String): NotificationRecord? =
            records.value.firstOrNull { it.envelope.eventId == eventId }

        override suspend fun save(record: NotificationRecord) {
            if (shouldFail) {
                shouldFail = false
                error("simulated storage failure")
            }
            records.value = listOf(record)
        }

        override suspend fun clear() {
            records.value = emptyList()
        }
    }
}
