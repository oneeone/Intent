package com.oneeone.intent.model

/**
 * 云端分类建议，字段与 D 的 classify 响应一一对应。
 *
 * 建议本身不携带 eventId：它描述的是「这类通知该怎么处理」的判断，最终挂到哪条事件上由本地决定。
 * 放在 model 层是因为网络层（core:network）要产出它、决策层（core:decision）要消费它，
 * 两侧都只依赖 model，不让 network 反过来依赖 decision。
 */
data class CloudSuggestion(
    val category: NotificationCategory,
    val risk: RiskLevel,
    val confidence: ConfidenceLevel,
    val suggestedAction: DecisionAction,
    val reasonCode: String,
)
