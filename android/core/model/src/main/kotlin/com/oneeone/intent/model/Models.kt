package com.oneeone.intent.model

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
) {
    init {
        require(id.isNotBlank()) { "Rule id cannot be blank" }
        require(name.isNotBlank()) { "Rule name cannot be blank" }
        require(priority in 0..100) { "Rule priority must be between 0 and 100" }
        require(version > 0) { "Rule version must be positive" }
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
)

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
