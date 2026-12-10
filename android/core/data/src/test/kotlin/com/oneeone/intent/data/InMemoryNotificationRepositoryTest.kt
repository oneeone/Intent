package com.oneeone.intent.data

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 内存通知仓储的行为约束。
 *
 * [RoomNotificationRepository] 必须与这里表现一致，`IF-06` 契约要求两条实现可互换。
 */
class InMemoryNotificationRepositoryTest {

    private fun record(eventId: String, key: String, decidedAt: Long): NotificationRecord = NotificationRecord(
        envelope = NotificationEnvelope(
            eventId = eventId,
            notificationKey = key,
            packageName = "com.example.delivery",
            postedAtEpochMillis = 1_764_561_600_000,
            title = "包裹状态更新",
            content = "您的包裹已到达配送站",
            categoryHint = NotificationCategory.LOGISTICS,
        ),
        decision = DecisionResult(
            eventId = eventId,
            action = DecisionAction.ARCHIVE,
            source = DecisionSource.LOCAL_RULE,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "LOCAL_RULE_MATCHED",
            decidedAtEpochMillis = decidedAt,
        ),
    )

    @Test
    fun `getByEventId returns the matching record`() = runTest {
        val repository = InMemoryNotificationRepository(
            listOf(record("evt-1", "fake|test|1", 100), record("evt-2", "fake|test|2", 200)),
        )

        val found = repository.getByEventId("evt-2")

        assertEquals("evt-2", found?.envelope?.eventId)
        assertEquals("fake|test|2", found?.envelope?.notificationKey)
    }

    @Test
    fun `getByEventId returns null when absent`() = runTest {
        val repository = InMemoryNotificationRepository(listOf(record("evt-1", "fake|test|1", 100)))

        assertNull(repository.getByEventId("evt-missing"))
    }

    @Test
    fun `getByEventId on empty repository returns null`() = runTest {
        assertNull(InMemoryNotificationRepository().getByEventId("evt-1"))
    }

    @Test
    fun `save deduplicates by notification key`() = runTest {
        val repository = InMemoryNotificationRepository()
        repository.save(record("evt-1", "fake|test|1", 100))
        repository.save(record("evt-2", "fake|test|1", 200))

        val records = repository.observeRecords().first()

        // 同一通知重投，notificationKey 相同，只保留一条且是最新的
        assertEquals(1, records.size)
        assertEquals("evt-2", records.single().envelope.eventId)
    }

    @Test
    fun `save keeps distinct keys apart`() = runTest {
        val repository = InMemoryNotificationRepository()
        repository.save(record("evt-1", "fake|test|1", 100))
        repository.save(record("evt-2", "fake|test|2", 200))

        assertEquals(2, repository.observeRecords().first().size)
    }

    @Test
    fun `clear empties the repository`() = runTest {
        val repository = InMemoryNotificationRepository(listOf(record("evt-1", "fake|test|1", 100)))
        repository.clear()

        assertEquals(emptyList<NotificationRecord>(), repository.observeRecords().first())
    }
}
