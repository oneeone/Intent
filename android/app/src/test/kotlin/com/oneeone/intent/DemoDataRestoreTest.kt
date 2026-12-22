package com.oneeone.intent

import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.InMemoryRuleRepository
import com.oneeone.intent.data.InMemoryRuleSnapshotRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.RuleRepository
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 「恢复演示数据」的库内清空与重建：整批写操作必须落在同一事务里。
 *
 * 用内存仓储模拟一个会回滚的事务执行器：如果清空/删除/写入有任何一步漏在事务外面，
 * 第二次写入种子规则失败时旧数据就回不来，下面的回归用例会直接失败。
 */
class DemoDataRestoreTest {

    private val oldRule = Rule(id = "old-1", name = "旧规则", action = DecisionAction.SILENCE, priority = 50)
    private val seedFirst = Rule(id = "seed-1", name = "种子一", action = DecisionAction.PROTECT, priority = 90)
    private val seedSecond = Rule(id = "seed-2", name = "种子二", action = DecisionAction.ARCHIVE, priority = 40)

    @Test
    fun `恢复演示数据在同一事务里替换规则和通知`() = runBlocking {
        val rules = InMemoryRuleRepository(listOf(oldRule))
        val notifications = InMemoryNotificationRepository(listOf(record("old-record")))
        var transactionCount = 0
        val stores = repositories(rules, notifications).copy(
            inTransaction = { block ->
                transactionCount += 1
                block()
            },
        )

        restoreDemoDataInStores(stores, listOf(seedFirst, seedSecond), listOf(record("seed-record")))

        assertEquals(1, transactionCount)
        assertEquals(
            setOf("seed-1", "seed-2"),
            rules.observeRules().first().map { it.id }.toSet(),
        )
        assertEquals(
            listOf("seed-record"),
            notifications.observeRecords().first().map { it.envelope.notificationKey },
        )
    }

    @Test
    fun `写入中途失败时回滚并保留原来的规则和通知`() = runBlocking {
        val rules = InMemoryRuleRepository(listOf(oldRule))
        val notifications = InMemoryNotificationRepository(listOf(record("old-record")))
        val failingRules = FailOnSaveRuleRepository(rules, failRuleId = "seed-2")
        val stores = repositories(failingRules, notifications).copy(
            inTransaction = { block ->
                val savedRules = rules.observeRules().first()
                val savedRecords = notifications.observeRecords().first()
                try {
                    block()
                } catch (error: Throwable) {
                    // 模拟 Room 事务回滚：退回进入事务前的数据，再把失败抛出去
                    rules.observeRules().first().forEach { rules.delete(it.id) }
                    savedRules.forEach { rules.save(it) }
                    notifications.clear()
                    savedRecords.forEach { notifications.save(it) }
                    throw error
                }
            },
        )

        val failure = runCatching {
            restoreDemoDataInStores(stores, listOf(seedFirst, seedSecond), listOf(record("seed-record")))
        }.exceptionOrNull()

        assertNotNull(failure)
        assertEquals(listOf("old-1"), rules.observeRules().first().map { it.id })
        assertEquals(
            listOf("old-record"),
            notifications.observeRecords().first().map { it.envelope.notificationKey },
        )
    }

    private fun repositories(rules: RuleRepository, notifications: InMemoryNotificationRepository) =
        AccountRepositories(
            rules = rules,
            notifications = notifications,
            snapshots = InMemoryRuleSnapshotRepository(),
        )

    private fun record(key: String): NotificationRecord {
        val envelope = NotificationEnvelope(
            eventId = "evt-$key",
            notificationKey = key,
            packageName = "com.example.demo",
            postedAtEpochMillis = 100,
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
            decidedAtEpochMillis = 100,
        )
        return NotificationRecord(envelope, decision)
    }

    private class FailOnSaveRuleRepository(
        private val delegate: RuleRepository,
        private val failRuleId: String,
    ) : RuleRepository {
        override fun observeRules(): Flow<List<Rule>> = delegate.observeRules()

        override suspend fun save(rule: Rule) {
            if (rule.id == failRuleId) error("模拟写入中途失败")
            delegate.save(rule)
        }

        override suspend fun delete(id: String) = delegate.delete(id)
    }
}