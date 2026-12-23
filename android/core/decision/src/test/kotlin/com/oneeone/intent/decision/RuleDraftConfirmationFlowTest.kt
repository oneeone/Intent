package com.oneeone.intent.decision

import com.oneeone.intent.model.CloudSuggestion
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import com.oneeone.intent.rule.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 自然语言规则闭环的本地一段：云端草稿 -> 用户确认 -> 组装成规则 -> 落库（这里用列表代替
 * Repository）-> 下一条通知命中。
 *
 * 只依赖纯 JVM 模块，不碰 Android，所以能在本地直接跑；落库那一段由 CI 的 androidTest 覆盖。
 */
class RuleDraftConfirmationFlowTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millisAt(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun serviceAt(nowMillis: Long) = LocalDecisionService(
        ruleEngine = RuleEngine(clock = { nowMillis }, zoneId = zone),
    )

    private fun envelope(
        title: String = "限时促销",
        content: String = "全场五折",
        category: NotificationCategory = NotificationCategory.PROMOTION,
    ) = NotificationEnvelope(
        eventId = "event-next",
        notificationKey = "fake|shop|next",
        packageName = "com.example.shop",
        postedAtEpochMillis = 1,
        title = title,
        content = content,
        categoryHint = category,
    )

    private fun draft(
        exceptions: RuleExceptions = RuleExceptions(),
        categories: Set<NotificationCategory> = setOf(NotificationCategory.PROMOTION),
    ) = RuleDraft(
        name = "夜间促销安静",
        packageNames = setOf("com.example.shop"),
        keywords = setOf("促销"),
        categories = categories,
        action = DecisionAction.SILENCE,
        priority = 60,
        confidence = ConfidenceLevel.MEDIUM,
        timeWindow = TimeWindow(startMinute = 22 * 60, endMinute = 7 * 60),
        exceptions = exceptions,
    )

    @Test
    fun `confirmed draft becomes a rule and hits the next notification`() {
        // 用户确认草稿后本地组装、保存
        val rules = mutableListOf(
            RuleDraftAssembler.assemble(draft(), id = "local-rule-1", confirmedByUser = true),
        )

        // 下一条同类通知，落在 22:00-07:00 窗内
        val result = serviceAt(millisAt(17, 23, 30)).decide(envelope(), rules)

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("local-rule-1", result.matchedRuleId)
        assertEquals(RuleEngine.RULE_TIME_WINDOW, result.reasonCode)
    }

    @Test
    fun `unconfirmed draft is rejected and leaves no rule behind`() {
        val rules = mutableListOf<Rule>()

        assertThrows(IllegalArgumentException::class.java) {
            rules += RuleDraftAssembler.assemble(draft(), id = "local-rule-2", confirmedByUser = false)
        }

        // 没存下规则，下一条通知仍是默认保护
        val result = serviceAt(millisAt(17, 23, 30)).decide(envelope(), rules)
        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertEquals(RuleEngine.NO_RULE_PROTECTED, result.reasonCode)
        assertNull(result.matchedRuleId)
    }

    @Test
    fun `saved rule does not hit outside its time window`() {
        val rules = listOf(RuleDraftAssembler.assemble(draft(), id = "local-rule-1", confirmedByUser = true))

        // 中午 12:00 在窗外
        val result = serviceAt(millisAt(17, 12, 0)).decide(envelope(), rules)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertNull(result.matchedRuleId)
    }

    @Test
    fun `saved rule is skipped when its exception hits`() {
        val rules = listOf(
            RuleDraftAssembler.assemble(
                draft(exceptions = RuleExceptions(titleKeywords = setOf("家人"))),
                id = "local-rule-1",
                confirmedByUser = true,
            ),
        )

        val result = serviceAt(millisAt(17, 23, 30))
            .decide(envelope(title = "家人转发的促销"), rules)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, result.source)
        assertNull(result.matchedRuleId)
    }

    @Test
    fun `saved rule still yields to the safety layer on otp`() {
        // 草稿不按类别过滤，只看包名和关键词，所以验证码通知也会命中这条 SILENCE 规则
        val rules = listOf(
            RuleDraftAssembler.assemble(draft(categories = emptySet()), id = "local-rule-1", confirmedByUser = true),
        )

        val result = serviceAt(millisAt(17, 23, 30))
            .decide(envelope(content = "验证码 123456", category = NotificationCategory.OTP), rules)

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals(DecisionSource.SAFETY_POLICY, result.source)
        assertEquals("OTP_PROTECTED", result.reasonCode)
        assertEquals("local-rule-1", result.matchedRuleId)
    }

    @Test
    fun `saved rule wins over the cloud suggestion for the next notification`() {
        val rules = listOf(RuleDraftAssembler.assemble(draft(), id = "local-rule-1", confirmedByUser = true))
        val service = CloudSuggestionDecision(
            localDecision = serviceAt(millisAt(17, 23, 30)),
            clock = { millisAt(17, 23, 30) },
        )

        val result = service.decide(
            envelope(),
            rules,
            CloudSuggestion(
                category = NotificationCategory.PROMOTION,
                risk = RiskLevel.LOW,
                confidence = ConfidenceLevel.HIGH,
                suggestedAction = DecisionAction.ARCHIVE,
                reasonCode = "PROMOTION",
            ),
        )

        assertEquals(DecisionAction.SILENCE, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
        assertEquals("local-rule-1", result.matchedRuleId)
    }
}
