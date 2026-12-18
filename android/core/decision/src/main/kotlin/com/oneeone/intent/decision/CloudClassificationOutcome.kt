package com.oneeone.intent.decision

import com.oneeone.intent.model.CloudSuggestion

/**
 * 云端分类这一次调用的结果，已经和传输层解耦。
 *
 * 网络层的 `CloudResult` 到这里的转换只有两种：
 * - `Success(value)` -> `Suggested(value.toCloudSuggestion(), latencyMillis)`
 * - `Failure(code)` -> `Failed(code)`
 *
 * [Failed] 里的失败码（MODEL_TIMEOUT / RATE_LIMITED / SERVICE_UNAVAILABLE /
 * MODEL_OUTPUT_INVALID / NETWORK_UNREACHABLE）由 [CloudSuggestionDecision.decide] 统一收口成
 * 「没有云端建议」：不产生云端候选，本地规则与安全保护原样生效。未知失败码也走同一条路。
 */
sealed interface CloudClassificationOutcome {

    /** 云端给出了建议，附带着这次分类的耗时。 */
    data class Suggested(
        val suggestion: CloudSuggestion,
        val latencyMillis: Long = 0,
    ) : CloudClassificationOutcome

    /** 云端失败，带固定失败码。 */
    data class Failed(val code: String) : CloudClassificationOutcome
}
