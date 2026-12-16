package com.oneeone.intent.model

/**
 * Normalized notification data shared by the notification adapter, rule engine,
 * safety layer and repositories.
 *
 * This model deliberately contains no Android framework objects. Producers may
 * fill title/content with an empty string when the source does not expose a
 * field; consumers must treat those values as missing data rather than as a
 * matching keyword. [postedAtEpochMillis] is Unix epoch time in milliseconds.
 * [categoryHint] and [sensitiveSignals] are optional hints in the serialized
 * contract and use their Kotlin defaults when omitted.
 */
data class NotificationEnvelope(
    val eventId: String,
    val notificationKey: String,
    val packageName: String,
    val channelId: String? = null,
    val postedAtEpochMillis: Long,
    val title: String,
    val content: String,
    val categoryHint: NotificationCategory = NotificationCategory.UNKNOWN,
    val sensitiveSignals: Set<SensitiveSignal> = emptySet(),
    val hasOpenAction: Boolean = false,
)

enum class NotificationCategory {
    OTP,
    FINANCE,
    HUMAN_MESSAGE,
    LOGISTICS,
    PROMOTION,
    SYSTEM,
    UNKNOWN,
}

enum class SensitiveSignal {
    OTP,
    PHONE,
    ID_CARD,
    BANK_CARD,
    ORDER_ID,
    AMOUNT,
    ADDRESS,
    PERSON_NAME,
}

data class Rule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val packageNames: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
    val categories: Set<NotificationCategory> = emptySet(),
    val action: DecisionAction,
    val priority: Int = 50,
    val version: Int = 1,
    val timeWindow: TimeWindow? = null,
    val exceptions: RuleExceptions = RuleExceptions(),
) {
    init {
        require(id.isNotBlank()) { "Rule id cannot be blank" }
        require(name.isNotBlank()) { "Rule name cannot be blank" }
        require(priority in 0..100) { "Rule priority must be between 0 and 100" }
        require(version > 0) { "Rule version must be positive" }
        require(timeWindow?.let { it.startMinute in 0..1439 && it.endMinute in 0..1439 } != false) {
            "Rule timeWindow minutes must be within 0..1439"
        }
    }
}

data class RuleDraft(
    val name: String,
    val packageNames: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
    val categories: Set<NotificationCategory> = emptySet(),
    val action: DecisionAction,
    val priority: Int,
    val confidence: ConfidenceLevel,
    val requiresConfirmation: Boolean = true,
    val timeWindow: TimeWindow? = null,
    val exceptions: RuleExceptions = RuleExceptions(),
)

/**
 * 规则生效的时间窗口。[startMinute] 与 [endMinute] 是当日分钟数（0..1439），
 * 当 endMinute 小于 startMinute 时表示跨午夜，例如 22:00 至次日 07:00。
 * [days] 为空表示每天。
 */
data class TimeWindow(
    val startMinute: Int,
    val endMinute: Int,
    val days: Set<DayOfWeek> = emptySet(),
) {
    init {
        require(startMinute in 0..1439) { "TimeWindow startMinute must be within 0..1439" }
        require(endMinute in 0..1439) { "TimeWindow endMinute must be within 0..1439" }
        require(startMinute != endMinute) { "TimeWindow startMinute and endMinute cannot be equal" }
    }

    /** 跨午夜：结束时间早于开始时间，例如 22:00 到次日 07:00。 */
    val crossesMidnight: Boolean get() = endMinute < startMinute
}

enum class DayOfWeek {
    MONDAY,
    TUESDAY,
    WEDNESDAY,
    THURSDAY,
    FRIDAY,
    SATURDAY,
    SUNDAY,
}

/**
 * 规则的排除条件。命中任何一项时该规则不生效，例外优先于普通条件。
 * [titleKeywords] 用于“家人消息除外”这类场景：按标题中的称呼或关键词判定，
 * 因为通知回调里通常拿不到联系人姓名。
 */
data class RuleExceptions(
    val packageNames: Set<String> = emptySet(),
    val keywords: Set<String> = emptySet(),
    val categories: Set<NotificationCategory> = emptySet(),
    val titleKeywords: Set<String> = emptySet(),
) {
    val isEmpty: Boolean
        get() = packageNames.isEmpty() &&
            keywords.isEmpty() &&
            categories.isEmpty() &&
            titleKeywords.isEmpty()
}

enum class DecisionAction {
    PROTECT,
    ALERT,
    SILENCE,
    ARCHIVE,
    DEFER,
}

enum class DecisionSource {
    SAFETY_POLICY,
    LOCAL_RULE,
    CLOUD_SUGGESTION,
    DEFAULT_POLICY,
}

enum class RiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL,
}

enum class ConfidenceLevel {
    LOW,
    MEDIUM,
    HIGH,
}

data class DecisionResult(
    val eventId: String,
    val action: DecisionAction,
    val source: DecisionSource,
    val risk: RiskLevel,
    val confidence: ConfidenceLevel,
    val reasonCode: String,
    val matchedRuleId: String? = null,
    val decidedAtEpochMillis: Long,
    val latencyMillis: Long = 0,
)

enum class VerificationLevel {
    FAKE_ONLY,
    EMULATOR_VERIFIED,
    DEVICE_REQUIRED,
    DEVICE_VERIFIED,
}

enum class AppRunState {
    UNCONFIGURED,
    READY_PAUSED,
    RUNNING,
    DEGRADED,
    DANGER_PAUSED,
}

data class HealthState(
    val appState: AppRunState,
    val notificationAccessGranted: Boolean,
    val policyAccessGranted: Boolean,
    val notificationPostingGranted: Boolean,
    val listenerConnected: Boolean,
    val preSilenceAvailable: Boolean,
    val proxyAlertAvailable: Boolean,
    val verificationLevel: VerificationLevel,
    val limitations: List<String> = emptyList(),
)
