package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 保留周期的清理口径。
 *
 * 三条回归用例对应评审提出的孤儿完成状态问题：通知按发布时间存活，完成状态只能跟着
 * 活下来的通知一起留，否则删除通知后完成状态还在，今日完成数和今日完成列表就会对不上。
 */
class RetentionPlanTest {

    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private val cutoff = now - 5 * day

    @Test
    fun `过期通知今天才标完成时通知和完成状态一起删`() {
        val stale = record("k-stale", postedAt = now - 30 * day)
        val plan = planRetention(
            records = listOf(stale),
            completed = mapOf("k-stale" to now),
            cutoff = cutoff,
        )

        assertTrue(plan.keptRecords.isEmpty())
        assertTrue(plan.keptCompleted.isEmpty())
        assertEquals(1, plan.removedCount)
        assertEquals(1, plan.droppedCompletedCount)
        assertTrue(plan.changed)
    }

    @Test
    fun `未过期通知及其完成状态都保留`() {
        val fresh = record("k-fresh", postedAt = now - 2 * day)
        val plan = planRetention(
            records = listOf(fresh),
            completed = mapOf("k-fresh" to now - day),
            cutoff = cutoff,
        )

        assertEquals(listOf("k-fresh"), plan.keptRecords.map { it.envelope.notificationKey })
        assertEquals(setOf("k-fresh"), plan.keptCompleted.keys)
        assertEquals(0, plan.removedCount)
        assertEquals(0, plan.droppedCompletedCount)
        assertFalse(plan.changed)
    }

    @Test
    fun `完成时间很早但通知仍在保留期内时不按完成时间提前删`() {
        val fresh = record("k-fresh", postedAt = now - day)
        val plan = planRetention(
            records = listOf(fresh),
            completed = mapOf("k-fresh" to now - 4 * day),
            cutoff = cutoff,
        )

        assertEquals(setOf("k-fresh"), plan.keptCompleted.keys)
        assertFalse(plan.changed)
    }

    @Test
    fun `存储里没有对应通知的完成状态在切身份装载时被剔除`() {
        val plan = planRetention(
            records = listOf(record("k-fresh", postedAt = now - day)),
            completed = mapOf("k-fresh" to now, "k-orphan" to now),
            cutoff = cutoff,
        )

        assertEquals(setOf("k-fresh"), plan.keptCompleted.keys)
        assertEquals(1, plan.droppedCompletedCount)
        assertEquals(0, plan.removedCount)
        assertTrue(plan.changed)
    }

    @Test
    fun `过期和未过期混在一起时只留下未过期的那条及其完成状态`() {
        val plan = planRetention(
            records = listOf(
                record("k-a", postedAt = now - 10 * day),
                record("k-b", postedAt = now - day),
            ),
            completed = mapOf("k-a" to now, "k-b" to now),
            cutoff = cutoff,
        )

        assertEquals(setOf("k-b"), plan.keptRecords.map { it.envelope.notificationKey }.toSet())
        assertEquals(setOf("k-b"), plan.keptCompleted.keys)
        assertEquals(1, plan.removedCount)
        assertEquals(1, plan.droppedCompletedCount)
    }

    @Test
    fun `不按时间清理时不会误删任何东西`() {
        val plan = planRetention(
            records = listOf(record("k-old", postedAt = now - 365 * day)),
            completed = mapOf("k-old" to now - 300 * day),
            cutoff = Long.MIN_VALUE,
        )

        assertEquals(1, plan.keptRecords.size)
        assertEquals(1, plan.keptCompleted.size)
        assertFalse(plan.changed)
    }

    private fun record(key: String, postedAt: Long): NotificationRecord {
        val envelope = NotificationEnvelope(
            eventId = "evt-$key",
            notificationKey = key,
            packageName = "com.example.demo",
            postedAtEpochMillis = postedAt,
            title = "标题",
            content = "内容",
        )
        val decision = DecisionResult(
            eventId = envelope.eventId,
            action = DecisionAction.ARCHIVE,
            source = DecisionSource.LOCAL_RULE,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "PROMOTION",
            decidedAtEpochMillis = postedAt,
        )
        return NotificationRecord(envelope, decision)
    }
}