package com.oneeone.intent.system

import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.VerificationLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 系统能力统一入口。业务层只依赖该接口，因此 Fake 与 Android 实现可以直接替换。 */
interface PlatformCapability {
    val healthState: StateFlow<HealthState>
    val protectionEnabled: StateFlow<Boolean>

    suspend fun refreshHealth()
    suspend fun setProtectionEnabled(enabled: Boolean): CapabilityResult
    suspend fun publishProxyAlert(request: ProxyAlertRequest): CapabilityResult
}

sealed interface CapabilityResult {
    data object Success : CapabilityResult
    data class Unsupported(val reason: String) : CapabilityResult
    data class Failure(val reason: String, val recoverable: Boolean) : CapabilityResult
}

/** 系统 API 探测到的原始状态；不包含任何界面判断。 */
data class SystemCapabilitySnapshot(
    val protectionEnabled: Boolean,
    val notificationAccessGranted: Boolean,
    val policyAccessGranted: Boolean,
    val notificationPostingGranted: Boolean,
    val listenerConnected: Boolean,
    val preSilenceAvailable: Boolean,
    val proxyAlertAvailable: Boolean,
    val verificationLevel: VerificationLevel,
    val limitations: List<String> = emptyList(),
)

/**
 * 纯 Kotlin 状态判定器，保证 Fake、Android 与 C 的健康页使用同一套状态规则。
 * 未授权为未配置；用户主动关闭为就绪暂停；保护开启后监听断开则安全暂停；
 * 监听可用但辅助能力缺失时降级运行；所有声明能力都可用时才正常运行。
 */
object HealthStateReducer {
    fun reduce(snapshot: SystemCapabilitySnapshot): HealthState {
        val appState = when {
            !snapshot.notificationAccessGranted -> AppRunState.UNCONFIGURED
            !snapshot.protectionEnabled -> AppRunState.READY_PAUSED
            !snapshot.listenerConnected -> AppRunState.DANGER_PAUSED
            snapshot.policyAccessGranted &&
                snapshot.notificationPostingGranted &&
                snapshot.preSilenceAvailable &&
                snapshot.proxyAlertAvailable -> AppRunState.RUNNING
            else -> AppRunState.DEGRADED
        }

        return HealthState(
            appState = appState,
            notificationAccessGranted = snapshot.notificationAccessGranted,
            policyAccessGranted = snapshot.policyAccessGranted,
            notificationPostingGranted = snapshot.notificationPostingGranted,
            listenerConnected = snapshot.notificationAccessGranted && snapshot.listenerConnected,
            preSilenceAvailable = snapshot.preSilenceAvailable,
            proxyAlertAvailable = snapshot.proxyAlertAvailable,
            verificationLevel = snapshot.verificationLevel,
            limitations = snapshot.limitations.distinct(),
        )
    }
}

data class ProxyAlertRequest(
    val notificationId: Int,
    val title: String,
    val content: String,
    val notificationTag: String? = null,
) {
    internal fun validationFailure(): CapabilityResult.Failure? = when {
        title.isBlank() -> CapabilityResult.Failure("代理提醒标题不能为空", recoverable = true)
        content.isBlank() -> CapabilityResult.Failure("代理提醒内容不能为空", recoverable = true)
        else -> null
    }
}

fun interface ProxyAlertPublisher {
    suspend fun publish(request: ProxyAlertRequest): CapabilityResult
}

/** 可在单元测试中核对实际发出了哪些代理提醒。 */
class FakeProxyAlertPublisher(
    private val result: CapabilityResult = CapabilityResult.Success,
) : ProxyAlertPublisher {
    private val mutablePublished = mutableListOf<ProxyAlertRequest>()
    val published: List<ProxyAlertRequest> get() = mutablePublished.toList()

    override suspend fun publish(request: ProxyAlertRequest): CapabilityResult {
        if (result == CapabilityResult.Success) mutablePublished += request
        return result
    }
}

class FakePlatformCapability(
    initialSnapshot: SystemCapabilitySnapshot = defaultFakeSnapshot(),
    private val proxyAlertPublisher: ProxyAlertPublisher = FakeProxyAlertPublisher(),
) : PlatformCapability {
    private var snapshot = initialSnapshot
    private val mutableProtectionEnabled = MutableStateFlow(initialSnapshot.protectionEnabled)
    override val protectionEnabled: StateFlow<Boolean> = mutableProtectionEnabled.asStateFlow()

    private val mutableHealthState = MutableStateFlow(HealthStateReducer.reduce(initialSnapshot))
    override val healthState: StateFlow<HealthState> = mutableHealthState.asStateFlow()

    override suspend fun refreshHealth() {
        mutableHealthState.value = HealthStateReducer.reduce(snapshot)
    }

    override suspend fun setProtectionEnabled(enabled: Boolean): CapabilityResult {
        mutableProtectionEnabled.value = enabled
        snapshot = snapshot.copy(protectionEnabled = enabled)
        mutableHealthState.value = HealthStateReducer.reduce(snapshot)
        return CapabilityResult.Success
    }

    override suspend fun publishProxyAlert(request: ProxyAlertRequest): CapabilityResult {
        if (!snapshot.proxyAlertAvailable) {
            return CapabilityResult.Unsupported("当前 Fake 场景未提供代理提醒能力")
        }
        request.validationFailure()?.let { return it }
        return proxyAlertPublisher.publish(request)
    }

    /** 供 Fake 联调切换权限或连接状态，Android 生产实现不暴露该入口。 */
    suspend fun updateSnapshot(newSnapshot: SystemCapabilitySnapshot) {
        snapshot = newSnapshot
        mutableProtectionEnabled.value = newSnapshot.protectionEnabled
        refreshHealth()
    }

    companion object {
        fun defaultFakeSnapshot() = SystemCapabilitySnapshot(
            protectionEnabled = false,
            notificationAccessGranted = true,
            policyAccessGranted = true,
            notificationPostingGranted = true,
            listenerConnected = true,
            preSilenceAvailable = false,
            proxyAlertAvailable = true,
            verificationLevel = VerificationLevel.FAKE_ONLY,
            limitations = listOf("Fake 数据仅验证状态流转；系统预静音与代理提醒仍需真机验证"),
        )
    }
}
