package com.oneeone.intent

import com.oneeone.intent.data.InMemoryRuleSnapshotRepository
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 解释页的规则名要按「这条判断发生的时刻」还原，不能拿当前规则名顶替。
 *
 * 场景就是用户改过规则名、或者干脆把规则删了，历史通知的解释不能跟着变。
 */
class RuleNameAtDecisionTest {

    private fun rule(name: String, version: Int) = Rule(
        id = "r1",
        name = name,
        action = DecisionAction.ARCHIVE,
        priority = 50,
        version = version,
    )

    @Test
    fun `改过名的规则按当时那一版显示`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()
        repo.record(RuleSnapshot(rule("促销收纳", 1), savedAtEpochMillis = 1_000))
        repo.record(RuleSnapshot(rule("促销与广告收纳", 2), savedAtEpochMillis = 5_000))

        // 决策发生在改名之前
        assertEquals(
            "促销收纳",
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 2_000, currentName = "促销与广告收纳"),
        )
        // 决策发生在改名之后
        assertEquals(
            "促销与广告收纳",
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 6_000, currentName = "促销与广告收纳"),
        )
    }

    @Test
    fun `同一毫秒取版本号大的那条快照`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()
        repo.record(RuleSnapshot(rule("旧名", 3), savedAtEpochMillis = 9_000))
        repo.record(RuleSnapshot(rule("新名", 4), savedAtEpochMillis = 9_000))

        assertEquals(
            "新名",
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 9_000, currentName = null),
        )
    }

    @Test
    fun `规则被删掉也还能显示当时的名字`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()
        repo.record(RuleSnapshot(rule("物流提醒", 1), savedAtEpochMillis = 1_000))

        assertEquals(
            "物流提醒",
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 2_000, currentName = null),
        )
    }

    @Test
    fun `没有快照时退回当前规则名`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()

        assertEquals(
            "现在的名字",
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 2_000, currentName = "现在的名字"),
        )
    }

    @Test
    fun `没有快照也没有当前规则时返回空，交给页面写规则已删除`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()

        assertNull(resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 2_000, currentName = null))
    }

    @Test
    fun `决策早于第一条快照时不倒着编名字`() = runBlocking {
        val repo = InMemoryRuleSnapshotRepository()
        repo.record(RuleSnapshot(rule("后来才有的规则", 1), savedAtEpochMillis = 8_000))

        // 决策在快照之前，说明这条判断发生时规则还没被记录过，只能退回当前值
        assertEquals(
            null,
            resolveRuleNameAtDecision(repo, "r1", decidedAtEpochMillis = 1_000, currentName = null),
        )
    }
}