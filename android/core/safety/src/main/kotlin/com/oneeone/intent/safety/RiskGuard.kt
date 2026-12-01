package com.oneeone.intent.safety

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.SensitiveSignal

class RiskGuard(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun apply(envelope: NotificationEnvelope, candidate: DecisionResult): DecisionResult {
        val protectedReason = protectionReason(envelope, candidate) ?: return candidate
        return candidate.copy(
            action = DecisionAction.PROTECT,
            source = DecisionSource.SAFETY_POLICY,
            risk = protectedReason.risk,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = protectedReason.code,
            decidedAtEpochMillis = clock(),
        )
    }

    private fun protectionReason(
        envelope: NotificationEnvelope,
        candidate: DecisionResult,
    ): ProtectionReason? {
        if (envelope.title.isBlank() && envelope.content.isBlank()) {
            return ProtectionReason("FIELDS_MISSING_PROTECTED", RiskLevel.HIGH)
        }
        if (envelope.categoryHint == NotificationCategory.OTP || SensitiveSignal.OTP in envelope.sensitiveSignals) {
            return ProtectionReason("OTP_PROTECTED", RiskLevel.HIGH)
        }
        if (envelope.categoryHint == NotificationCategory.FINANCE ||
            envelope.sensitiveSignals.any { it == SensitiveSignal.BANK_CARD || it == SensitiveSignal.AMOUNT }
        ) {
            return ProtectionReason("FINANCE_PROTECTED", RiskLevel.CRITICAL)
        }
        if (candidate.confidence == ConfidenceLevel.LOW && candidate.action != DecisionAction.PROTECT) {
            return ProtectionReason("LOW_CONFIDENCE_PROTECTED", RiskLevel.HIGH)
        }
        if (candidate.risk >= RiskLevel.HIGH && candidate.action != DecisionAction.PROTECT) {
            return ProtectionReason("HIGH_RISK_PROTECTED", candidate.risk)
        }
        return null
    }

    private data class ProtectionReason(val code: String, val risk: RiskLevel)
}
