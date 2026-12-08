package com.oneeone.intent

import com.oneeone.intent.feature.inbox.CorrectionReason
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.SensitiveSignal

/**
 * 一条纠错记录，字段严格对齐 IF-08 的 CorrectionEvent：
 * 只存动作、原因、来源等标签信息，不存通知原文；`reason` 为 OTHER 时 `reasonNote` 必填。
 */
data class CorrectionEvent(
    val correctionId: String,
    val eventId: String,
    val correctedAtEpochMillis: Long,
    val fromAction: DecisionAction,
    val toAction: DecisionAction,
    val reason: CorrectionReason,
    val reasonNote: String? = null,
    val source: DecisionSource? = null,
    val matchedRuleId: String? = null,
    val categoryHint: NotificationCategory? = null,
    val sensitiveSignals: Set<SensitiveSignal> = emptySet(),
    val appVersionName: String? = null,
    val ruleDraftVersion: Int? = null,
)
