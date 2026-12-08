package com.oneeone.intent.data

import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * [RoomRuleRepository] 与 [InMemoryRuleRepository] 的行为一致性。
 *
 * `IF-06` 契约要求两条实现可互换：C 在 Fake 上开发，切到 Room 时不应出现行为差异。
 * 这里用替身 DAO 顶替 Layer 1，把仓储的语义（排序、按 id 整体替换、删除静默忽略）
 * 拉进不依赖 Android 运行时的单元测试；SQL 本身的正确性由 androidTest 兜。
 */
class RoomRuleRepositoryTest {

    private fun rule(
        id: String,
        name: String,
        priority: Int = 50,
        version: Int = 1,
        action: DecisionAction = DecisionAction.ARCHIVE,
    ) = Rule(
        id = id,
        name = name,
        priority = priority,
        version = version,
        action = action,
    )

    @Test
    fun `observeRules sorts by priority desc then name asc`() = runTest {
        val repository = RoomRuleRepository(FakeRuleDao())

        repository.save(rule("r-1", "B 规则", priority = 40))
        repository.save(rule("r-2", "A 规则", priority = 40))
        repository.save(rule("r-3", "高优先级", priority = 90))

        val names = repository.observeRules().first().map(Rule::name)

        assert(names == listOf("高优先级", "A 规则", "B 规则")) { "实际顺序：$names" }
    }

    @Test
    fun `save replaces the whole rule with the same id`() = runTest {
        val repository = RoomRuleRepository(FakeRuleDao())
        repository.save(rule("r-1", "旧名字", priority = 30))
        repository.save(rule("r-1", "新名字", priority = 80, version = 2, action = DecisionAction.SILENCE))

        val rules = repository.observeRules().first()

        assert(rules.size == 1) { "同 id 应只留一条，实际 ${rules.size} 条" }
        val saved = rules.single()
        assert(saved.name == "新名字") { "name 未整体替换：${saved.name}" }
        assert(saved.priority == 80) { "priority 未整体替换：${saved.priority}" }
        assert(saved.version == 2) { "version 未整体替换：${saved.version}" }
        assert(saved.action == DecisionAction.SILENCE) { "action 未整体替换：${saved.action}" }
    }

    @Test
    fun `delete removes by id and ignores unknown id`() = runTest {
        val repository = RoomRuleRepository(FakeRuleDao())
        repository.save(rule("r-1", "保留"))
        repository.save(rule("r-2", "删除"))

        repository.delete("r-2")
        repository.delete("r-not-exist")

        val ids = repository.observeRules().first().map(Rule::id)

        assert(ids == listOf("r-1")) { "删除后剩：$ids" }
    }

    @Test
    fun `time window and exceptions survive a save and reload`() = runTest {
        val repository = RoomRuleRepository(FakeRuleDao())
        val source = Rule(
            id = "rule-night",
            name = "工作日晚间娱乐通知静默",
            packageNames = setOf("com.example.news", "com.example.video"),
            keywords = setOf("推荐", "热点"),
            categories = setOf(NotificationCategory.PROMOTION),
            action = DecisionAction.SILENCE,
            priority = 60,
            version = 3,
            timeWindow = TimeWindow(
                startMinute = 1320,
                endMinute = 420,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            ),
            exceptions = RuleExceptions(
                packageNames = setOf("com.example.chat"),
                keywords = setOf("转账"),
                categories = setOf(NotificationCategory.OTP, NotificationCategory.FINANCE),
                titleKeywords = setOf("妈妈", "爸爸"),
            ),
        )

        repository.save(source)
        val loaded = repository.observeRules().first().single()

        assert(loaded.timeWindow == source.timeWindow) { "时间窗丢失或变形：${loaded.timeWindow}" }
        assert(loaded.exceptions == source.exceptions) { "例外条件丢失或变形：${loaded.exceptions}" }
        assert(loaded == source) { "整条规则往返不一致" }
    }
}

/**
 * 替身 DAO：只实现仓储用到的三个方法，语义对齐 [RuleDao] 的 SQL。
 *
 * `observeAll` 手写排序而不是照抄 SQL，是因为这里要验证的是仓储加 DAO 这一层的契约，
 * 不是验证 SQLite 会不会排。SQL 写法由 androidTest 里的数据库用例保证。
 */
private class FakeRuleDao : RuleDao {
    private val rules = MutableStateFlow<Map<String, RuleEntity>>(emptyMap())

    override fun observeAll(): Flow<List<RuleEntity>> = rules.asStateFlow().map { snapshot ->
        snapshot.values.sortedWith(
            compareByDescending<RuleEntity> { it.priority }.thenBy { it.name },
        )
    }

    override suspend fun upsert(rule: RuleEntity) {
        rules.value = rules.value + (rule.id to rule)
    }

    override suspend fun delete(id: String) {
        rules.value = rules.value - id
    }
}
