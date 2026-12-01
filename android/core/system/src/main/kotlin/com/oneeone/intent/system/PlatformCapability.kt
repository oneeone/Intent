package com.oneeone.intent.system

import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface PlatformCapability {
    val healthState: StateFlow<HealthState>

    suspend fun refreshHealth()
    suspend fun setProtectionEnabled(enabled: Boolean): CapabilityResult
}

sealed interface CapabilityResult {
    data object Success : CapabilityResult
    data class Unsupported(val reason: String) : CapabilityResult
    data class Failure(val reason: String, val recoverable: Boolean) : CapabilityResult
}

class FakePlatformCapability : PlatformCapability {
    private val mutableHealthState = MutableStateFlow(fakeHealthState(enabled = false))
    override val healthState: StateFlow<HealthState> = mutableHealthState.asStateFlow()

    override suspend fun refreshHealth() {
        mutableHealthState.value = mutableHealthState.value.copy(
            limitations = listOf("当前为 Fake 系统能力，预静音和代理提醒需要真机验证"),
        )
    }

    override suspend fun setProtectionEnabled(enabled: Boolean): CapabilityResult {
        mutableHealthState.value = fakeHealthState(enabled)
        return CapabilityResult.Success
    }

    private fun fakeHealthState(enabled: Boolean) = HealthState(
        appState = if (enabled) AppRunState.DEGRADED else AppRunState.READY_PAUSED,
        notificationAccessGranted = true,
        policyAccessGranted = true,
        notificationPostingGranted = true,
        listenerConnected = true,
        preSilenceAvailable = false,
        proxyAlertAvailable = true,
        verificationLevel = VerificationLevel.FAKE_ONLY,
        limitations = listOf("无真机：系统预静音标记为不可验证"),
    )
}
