package com.oneeone.intent.data

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 内存规则仓储的行为约束。
 *
 * [RoomRuleRepository] 背后的 DAO 是 `ORDER BY priority DESC, name ASC`，`IF-06` 契约要求两条
 * 实现在排序、覆盖和删除语义上可互换。这里锁的是顺序，不只是内容。
 */
class InMemoryRuleRepositoryTest {

    private fun rule(id: String, name: String, priority: Int) = Rule(
        id = id,
        name = name,
        action = DecisionAction.ARCHIVE,
        priority = priority,
    )

    @Test
    fun `observeRules orders initial rules by priority then name`() = runTest {
        val repository = InMemoryRuleRepository(
            listOf(
                rule("r-low", "b-rule", 10),
                rule("r-high", "z-rule", 90),
                rule("r-mid-a", "a-rule", 50),
                rule("r-mid-b", "b-rule", 50),
            ),
        )

        assertEquals(
            listOf("r-high", "r-mid-a", "r-mid-b", "r-low"),
            repository.observeRules().first().map { it.id },
        )
    }

    @Test
    fun `save keeps the order stable after insert`() = runTest {
        val repository = InMemoryRuleRepository(listOf(rule("r-low", "low", 10)))
        repository.save(rule("r-high", "high", 90))

        assertEquals(listOf("r-high", "r-low"), repository.observeRules().first().map { it.id })
    }

    @Test
    fun `save replaces the rule with the same id instead of appending`() = runTest {
        val repository = InMemoryRuleRepository(listOf(rule("r-1", "旧名字", 10)))
        repository.save(rule("r-1", "新名字", 10))

        val rules = repository.observeRules().first()
        assertEquals(1, rules.size)
        assertEquals("新名字", rules.single().name)
    }

    @Test
    fun `delete removes the rule and ignores unknown ids`() = runTest {
        val repository = InMemoryRuleRepository(listOf(rule("r-1", "one", 10), rule("r-2", "two", 20)))

        repository.delete("r-1")
        repository.delete("r-missing")

        assertEquals(listOf("r-2"), repository.observeRules().first().map { it.id })
    }
}
