package com.oneeone.intent.system

import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel

/** A serializable, non-sensitive snapshot used by the demo and regression reports. */
data class SystemDiagnosticsReport(
    val generatedAtEpochMillis: Long,
    val appState: AppRunState,
    val verificationLevel: VerificationLevel,
    val protectionEnabled: Boolean,
    val notificationAccessGranted: Boolean,
    val listenerConnected: Boolean,
    val notificationPostingGranted: Boolean,
    val proxyAlertAvailable: Boolean,
    val limitations: List<String>,
) {
    fun asText(): String = buildString {
        appendLine("generatedAt=$generatedAtEpochMillis")
        appendLine("appState=$appState")
        appendLine("verificationLevel=$verificationLevel")
        appendLine("protectionEnabled=$protectionEnabled")
        appendLine("notificationAccessGranted=$notificationAccessGranted")
        appendLine("listenerConnected=$listenerConnected")
        appendLine("notificationPostingGranted=$notificationPostingGranted")
        appendLine("proxyAlertAvailable=$proxyAlertAvailable")
        appendLine("limitations=${limitations.joinToString(" | ")}")
    }
}

object SystemDiagnostics {
    fun capture(
        healthState: HealthState,
        protectionEnabled: Boolean,
        generatedAtEpochMillis: Long = System.currentTimeMillis(),
    ): SystemDiagnosticsReport = SystemDiagnosticsReport(
        generatedAtEpochMillis = generatedAtEpochMillis,
        appState = healthState.appState,
        verificationLevel = healthState.verificationLevel,
        protectionEnabled = protectionEnabled,
        notificationAccessGranted = healthState.notificationAccessGranted,
        listenerConnected = healthState.listenerConnected,
        notificationPostingGranted = healthState.notificationPostingGranted,
        proxyAlertAvailable = healthState.proxyAlertAvailable,
        limitations = healthState.limitations,
    )
}
