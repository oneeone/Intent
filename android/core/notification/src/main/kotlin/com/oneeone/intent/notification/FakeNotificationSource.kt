package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.SensitiveSignal
import java.util.concurrent.atomic.AtomicLong

enum class FakeNotificationScenario(val slug: String) {
    OTP("otp"),
    FINANCE("finance"),
    LOGISTICS("logistics"),
    HUMAN_MESSAGE("human-message"),
    PROMOTION("promotion"),
    MISSING_FIELDS("missing-fields"),
}

data class FakeNotificationOverrides(
    val packageName: String? = null,
    val channelId: String? = null,
    val postedAtEpochMillis: Long? = null,
    val title: String? = null,
    val content: String? = null,
    val categoryHint: NotificationCategory? = null,
    val sensitiveSignals: Set<SensitiveSignal>? = null,
    val hasOpenAction: Boolean? = null,
)

object FakeNotificationSource {
    fun create(
        scenario: FakeNotificationScenario,
        sequence: Long,
        now: Long = System.currentTimeMillis(),
        overrides: FakeNotificationOverrides = FakeNotificationOverrides(),
    ): NotificationEnvelope {
        require(sequence >= 0) { "Fake notification sequence cannot be negative" }
        val template = scenario.template()
        return NotificationEnvelope(
            eventId = "fake-${scenario.slug}-$sequence",
            notificationKey = "fake|${scenario.slug}|$sequence",
            packageName = overrides.packageName ?: template.packageName,
            channelId = overrides.channelId ?: template.channelId,
            postedAtEpochMillis = overrides.postedAtEpochMillis ?: now,
            title = overrides.title ?: template.title,
            content = overrides.content ?: template.content,
            categoryHint = overrides.categoryHint ?: template.categoryHint,
            sensitiveSignals = overrides.sensitiveSignals ?: template.sensitiveSignals,
            hasOpenAction = overrides.hasOpenAction ?: template.hasOpenAction,
        )
    }

    fun samples(now: Long = System.currentTimeMillis()): List<NotificationEnvelope> = listOf(
        create(FakeNotificationScenario.LOGISTICS, sequence = 0, now = now).copy(
            eventId = "fake-logistics",
            notificationKey = "fake|logistics",
        ),
        create(FakeNotificationScenario.PROMOTION, sequence = 0, now = now - 1_000).copy(
            eventId = "fake-promotion",
            notificationKey = "fake|promotion",
        ),
        create(FakeNotificationScenario.HUMAN_MESSAGE, sequence = 0, now = now - 2_000).copy(
            eventId = "fake-message",
            notificationKey = "fake|message",
        ),
    )

    private fun FakeNotificationScenario.template(): ScenarioTemplate = when (this) {
        FakeNotificationScenario.OTP -> ScenarioTemplate(
            packageName = "com.example.security",
            channelId = "account_security",
            title = "登录安全验证",
            content = "您的验证码为 [OTP]，请勿向他人透露",
            categoryHint = NotificationCategory.OTP,
            sensitiveSignals = setOf(SensitiveSignal.OTP),
            hasOpenAction = true,
        )

        FakeNotificationScenario.FINANCE -> ScenarioTemplate(
            packageName = "com.example.bank",
            channelId = "transaction_alerts",
            title = "账户交易提醒",
            content = "账户发生一笔 [AMOUNT] 交易，请确认是否本人操作",
            categoryHint = NotificationCategory.FINANCE,
            sensitiveSignals = setOf(SensitiveSignal.AMOUNT, SensitiveSignal.BANK_CARD),
            hasOpenAction = true,
        )

        FakeNotificationScenario.LOGISTICS -> ScenarioTemplate(
            packageName = "com.example.delivery",
            channelId = "delivery_status",
            title = "包裹状态更新",
            content = "您的包裹已到达配送站",
            categoryHint = NotificationCategory.LOGISTICS,
            sensitiveSignals = setOf(SensitiveSignal.ORDER_ID),
            hasOpenAction = true,
        )

        FakeNotificationScenario.HUMAN_MESSAGE -> ScenarioTemplate(
            packageName = "com.example.chat",
            channelId = "direct_messages",
            title = "新消息",
            content = "可以帮我确认一下吗",
            categoryHint = NotificationCategory.HUMAN_MESSAGE,
            sensitiveSignals = emptySet(),
            hasOpenAction = true,
        )

        FakeNotificationScenario.PROMOTION -> ScenarioTemplate(
            packageName = "com.example.shop",
            channelId = "marketing",
            title = "限时优惠",
            content = "今日活动即将结束",
            categoryHint = NotificationCategory.PROMOTION,
            sensitiveSignals = emptySet(),
            hasOpenAction = false,
        )

        FakeNotificationScenario.MISSING_FIELDS -> ScenarioTemplate(
            packageName = "com.example.incomplete",
            channelId = null,
            title = "",
            content = "",
            categoryHint = NotificationCategory.UNKNOWN,
            sensitiveSignals = emptySet(),
            hasOpenAction = false,
        )
    }

    private data class ScenarioTemplate(
        val packageName: String,
        val channelId: String?,
        val title: String,
        val content: String,
        val categoryHint: NotificationCategory,
        val sensitiveSignals: Set<SensitiveSignal>,
        val hasOpenAction: Boolean,
    )
}

class FakeNotificationTester(
    private val sink: (NotificationEnvelope) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    startSequence: Long = 0,
) {
    private val sequence = AtomicLong(startSequence)

    init {
        require(startSequence >= 0) { "Fake notification start sequence cannot be negative" }
    }

    fun send(
        scenario: FakeNotificationScenario,
        overrides: FakeNotificationOverrides = FakeNotificationOverrides(),
    ): NotificationEnvelope = FakeNotificationSource.create(
        scenario = scenario,
        sequence = sequence.incrementAndGet(),
        now = clock(),
        overrides = overrides,
    ).also(sink)

    fun sendAll(
        scenarios: List<FakeNotificationScenario> = FakeNotificationScenario.entries,
    ): List<NotificationEnvelope> = scenarios.map { scenario -> send(scenario) }
}
