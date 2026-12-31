package com.oneeone.intent.network

import com.oneeone.intent.model.CloudSuggestion
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.RuleDraft

interface CloudGateway {
    suspend fun compileRule(text: String, locale: String = "zh-CN"): CloudResult<RuleDraft>
    suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification>

    /** 请求下发一条登录验证码。服务端负责生成、限频和过期，客户端只负责发起。 */
    suspend fun requestLoginCode(phoneNumber: String): CloudResult<Unit>

    /** 用手机号与验证码换登录态。成功时返回该手机号。 */
    suspend fun loginWithCode(phoneNumber: String, code: String): CloudResult<String>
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
    /**
     * [requestId] and [retryAfterSeconds] are optional transport metadata. Retry-After is exposed
     * as delta seconds only when the server supplied a valid non-negative integer; scheduling a
     * retry remains the caller's decision.
     */
    data class Failure(
        val code: String,
        val recoverable: Boolean,
        val requestId: String? = null,
        val retryAfterSeconds: Long? = null,
    ) : CloudResult<Nothing>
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

    override suspend fun requestLoginCode(phoneNumber: String): CloudResult<Unit> {
        if (!phoneNumber.matches(Regex("^1\\d{10}$"))) {
            return CloudResult.Failure("PHONE_INVALID", recoverable = false)
        }
        // 真实通道由服务端 SmsSender 决定（控制台 / 邮件 / 云短信）；演示实现固定下发演示码。
        return CloudResult.Success(Unit, "mock-code")
    }

    override suspend fun loginWithCode(phoneNumber: String, code: String): CloudResult<String> {
        if (!phoneNumber.matches(Regex("^1\\d{10}$"))) {
            return CloudResult.Failure("PHONE_INVALID", recoverable = false)
        }
        if (code != DEV_LOGIN_CODE) {
            return CloudResult.Failure("CODE_INVALID", recoverable = false)
        }
        return CloudResult.Success(phoneNumber, "mock-login")
    }

    companion object {
        /** 演示环境唯一有效的验证码，与服务端 ConsoleSmsSender 打日志的内容保持一致。 */
        const val DEV_LOGIN_CODE = "123456"
    }
}
