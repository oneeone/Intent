package com.oneeone.intent.rule

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleEngineTest {
    private val envelope = NotificationEnvelope(
        eventId = "event-1",
        notificationKey = "key-1",
        packageName = "com.example.delivery",
        postedAtEpochMillis = 1,
        title = "包裹已到站",
        content = "请准备取件",
        categoryHint = NotificationCategory.LOGISTICS,
    )

    @Test
    fun `highest priority matching rule wins`() {
        val result = RuleEngine { 100 }.decide(
            envelope,
            listOf(
                Rule("low", "低优先级", categories = setOf(NotificationCategory.LOGISTICS), action = DecisionAction.ARCHIVE, priority = 20),
                Rule("high", "高优先级", keywords = setOf("取件"), action = DecisionAction.ALERT, priority = 80),
            ),
        )

        assertEquals("high", result.matchedRuleId)
        assertEquals(DecisionAction.ALERT, result.action)
        assertEquals(DecisionSource.LOCAL_RULE, result.source)
    }

    @Test
    fun `no match defaults to protect`() {
        val result = RuleEngine { 100 }.decide(envelope, emptyList())

        assertEquals(DecisionAction.PROTECT, result.action)
        assertEquals("NO_RULE_PROTECTED", result.reasonCode)
    }
}
