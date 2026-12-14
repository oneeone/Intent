package com.oneeone.intent.data

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 规则快照历史的行为约束。
 *
 * [RoomRuleSnapshotRepository] 必须与这里一致：`version` 降序、同版本覆盖、删除规则不动历史。
 */
class InMemoryRuleSnapshotRepositoryTest {

    private fun rule(id: String, version: Int, action: DecisionAction = DecisionAction.SILENCE) =
        Rule(id = id, name = "规则 $id v$version", action = action, version = version)

    private fun snapshot(id: String, version: Int, savedAt: Long = version.toLong()) =
        RuleSnapshot(rule = rule(id, version), savedAtEpochMillis = savedAt)

    @Test
    fun `observeHistory returns newest version first`() = runTest {
        val repository = InMemoryRuleSnapshotRepository(
            listOf(snapshot("r1", 1), snapshot("r1", 3), snapshot("r1", 2)),
        )

        assertEquals(listOf(3, 2, 1), repository.observeHistory("r1").first().map { it.version })
    }

    @Test
    fun `observeHistory only returns the requested rule`() = runTest {
        val repository = InMemoryRuleSnapshotRepository(listOf(snapshot("r1", 1), snapshot("r2", 7)))

        assertEquals(listOf("r1"), repository.observeHistory("r1").first().map { it.ruleId })
    }

    @Test
    fun `record overwrites the same rule and version`() = runTest {
        val repository = InMemoryRuleSnapshotRepository()
        repository.record(snapshot("r1", 2, savedAt = 100))
        repository.record(snapshot("r1", 2, savedAt = 300))

        val history = repository.observeHistory("r1").first()

        assertEquals(1, history.size)
        assertEquals(300L, history.single().savedAtEpochMillis)
    }

    @Test
    fun `record keeps different versions apart`() = runTest {
        val repository = InMemoryRuleSnapshotRepository()
        repository.record(snapshot("r1", 1))
        repository.record(snapshot("r1", 2))

        assertEquals(listOf(2, 1), repository.observeHistory("r1").first().map { it.version })
    }

    @Test
    fun `getSnapshot and latestSnapshot read the right row`() = runTest {
        val repository = InMemoryRuleSnapshotRepository(listOf(snapshot("r1", 1), snapshot("r1", 5)))

        assertEquals(5, repository.latestSnapshot("r1")?.version)
        assertEquals(1, repository.getSnapshot("r1", 1)?.version)
        assertNull(repository.getSnapshot("r1", 3))
        assertNull(repository.latestSnapshot("r-other"))
    }

    @Test
    fun `saving through the decorating repository records a snapshot`() = runTest {
        val rules = InMemoryRuleRepository()
        val snapshots = InMemoryRuleSnapshotRepository()
        val repository = SnapshottingRuleRepository(rules, snapshots, now = { 1_764_600_000_000 })

        repository.save(rule("r1", 2))

        val history = snapshots.observeHistory("r1").first()
        assertEquals(1, history.size)
        assertEquals(2, history.single().version)
        assertEquals(1_764_600_000_000, history.single().savedAtEpochMillis)
        assertEquals(1, rules.observeRules().first().size)
    }

    @Test
    fun `deleting a rule keeps its history`() = runTest {
        val rules = InMemoryRuleRepository()
        val snapshots = InMemoryRuleSnapshotRepository()
        val repository = SnapshottingRuleRepository(rules, snapshots, now = { 1L })

        repository.save(rule("r1", 1))
        repository.delete("r1")

        assertEquals(emptyList<Rule>(), rules.observeRules().first())
        assertEquals(1, snapshots.observeHistory("r1").first().size)
    }

    @Test
    fun `each save of a new version appends one snapshot`() = runTest {
        val rules = InMemoryRuleRepository()
        val snapshots = InMemoryRuleSnapshotRepository()
        var clock = 0L
        val repository = SnapshottingRuleRepository(rules, snapshots, now = { clock++ })

        repository.save(rule("r1", 1))
        repository.save(rule("r1", 2, action = DecisionAction.ARCHIVE))
        repository.save(rule("r1", 3))

        val history = snapshots.observeHistory("r1").first()
        assertEquals(listOf(3, 2, 1), history.map { it.version })
        assertEquals(DecisionAction.ARCHIVE, history[1].rule.action)
    }
}
