package com.oneeone.intent.network

import com.oneeone.intent.decision.CloudSuggestion
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.RuleDraft

interface CloudGateway {
    suspend fun compileRule(text: String, locale: String = "zh-CN"): CloudResult<RuleDraft>
    suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification>
}

data class CloudClassification(
    val category: NotificationCategory,
    val risk: RiskLevel,
    val confidence: ConfidenceLevel,
    val suggestedAction: DecisionAction,
    val reasonCode: String,
)

sealed interface CloudResult<out T> {
    data class Success<T>(val value: T, val requestId: String) : CloudResult<T>
    data class Failure(val code: String, val recoverable: Boolean) : CloudResult<Nothing>
}

/**
 * 云端分类结果转成本地裁决能吃的建议。失败结果由调用方自己转成 null 传给
 * [com.oneeone.intent.decision.CloudSuggestionDecision]，不用在这里吞掉错误码。
 */
fun CloudClassification.toCloudSuggestion(): CloudSuggestion = CloudSuggestion(
    category = category,
    risk = risk,
    confidence = confidence,
    suggestedAction = suggestedAction,
    reasonCode = reasonCode,
)

class MockCloudGateway : CloudGateway {
    override suspend fun compileRule(text: String, locale: String): CloudResult<RuleDraft> {
        val alert = text.contains("提醒") || text.contains("重要")
        return CloudResult.Success(
            value = RuleDraft(
                name = "待确认规则",
                keywords = listOfNotNull(
                    listOf("验证码", "快递", "物流", "促销", "优惠").firstOrNull(text::contains),
                ).toSet(),
                action = if (alert) DecisionAction.ALERT else DecisionAction.ARCHIVE,
                priority = if (alert) 80 else 50,
                confidence = ConfidenceLevel.MEDIUM,
            ),
            requestId = "mock-compile",
        )
    }

    override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
        val classification = when (envelope.categoryHint) {
            NotificationCategory.OTP -> CloudClassification(
                NotificationCategory.OTP,
                RiskLevel.HIGH,
                ConfidenceLevel.HIGH,
                DecisionAction.PROTECT,
                "OTP_PROTECTED",
            )
            NotificationCategory.PROMOTION -> CloudClassification(
                NotificationCategory.PROMOTION,
                RiskLevel.LOW,
                ConfidenceLevel.MEDIUM,
                DecisionAction.ARCHIVE,
                "PROMOTION",
            )
            else -> CloudClassification(
                NotificationCategory.UNKNOWN,
                RiskLevel.MEDIUM,
                ConfidenceLevel.LOW,
                DecisionAction.PROTECT,
                "UNKNOWN_PROTECTED",
            )
        }
        return CloudResult.Success(classification, "mock-classify")
    }
}
