package com.oneeone.intent

import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.HttpCloudGateway
import com.oneeone.intent.network.InMemoryAuthTokenStore
import com.oneeone.intent.network.MockCloudGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

internal data class CloudConnectionState(val connected: Boolean = false, val message: String = "尚未连接测试服务")
internal data class HttpCallEvidence(
    val operation: String, val code: String, val requestId: String?, val retryAfterSeconds: Long? = null,
)

/** The Application owns this instance, even when the listener starts before the UI. Tokens never go to preferences. */
internal class AppCloudRuntime(val httpEnabled: Boolean, val baseUrl: String) {
    private val sessions = InMemoryAuthTokenStore()
    private val generation = AtomicLong()
    private val mutableState = MutableStateFlow(CloudConnectionState())
    val state = mutableState.asStateFlow()
    private val mutableCalls = MutableStateFlow<List<HttpCallEvidence>>(emptyList())
    internal val calls = mutableCalls.asStateFlow()
    val gateway: CloudGateway = if (!httpEnabled) MockCloudGateway() else SessionCloudGateway(
        sessions = sessions,
        create = { token -> HttpCloudGateway(baseUrl, bearerToken = token) },
        onInvalidated = {
            generation.incrementAndGet()
            mutableState.value = CloudConnectionState(message = "连接已失效，请重新连接测试服务")
        },
        onCall = { operation, result ->
            val id = when (result) {
                is CloudResult.Success -> result.requestId
                is CloudResult.Failure -> result.requestId
            }?.takeIf { it.matches(Regex("[A-Za-z0-9_.-]{1,64}")) }
            val code = if (result is CloudResult.Failure) result.code else "OK"
            // Bounded, in-memory evidence contains no title, body, account name or token.
            val retryAfter = (result as? CloudResult.Failure)?.retryAfterSeconds
            mutableCalls.update { (it + HttpCallEvidence(operation, code, id, retryAfter)).takeLast(200) }
        },
    )

    suspend fun connect(username: String, password: String, register: Boolean): CloudConnectionState {
        check(httpEnabled)
        val attempt = synchronized(sessions) {
            sessions.clear()
            mutableState.value = CloudConnectionState(message = "正在连接测试服务")
            generation.incrementAndGet()
        }
        val result = HttpDemoAuthClient(baseUrl).connect(username, password, register)
        synchronized(sessions) {
            if (attempt != generation.get()) return mutableState.value
            mutableState.value = when (result) {
                is CloudResult.Success -> {
                    sessions.save(result.value)
                    CloudConnectionState(true, "已连接测试服务")
                }
                is CloudResult.Failure -> CloudConnectionState(message = when (result.code) {
                    "VALIDATION_ERROR" -> "账号或密码格式不正确"
                    "USER_EXISTS" -> "测试账号已存在，请使用登录"
                    "UNAUTHORIZED" -> "账号或密码不正确"
                    "RATE_LIMITED" -> "请求过于频繁，请稍后再试"
                    "NETWORK_UNREACHABLE", "TIMEOUT", "SERVICE_UNAVAILABLE" -> "连接失败，请确认测试服务已启动"
                    else -> "测试服务响应异常，请检查版本"
                })
            }
            return mutableState.value
        }
    }

    fun disconnect() {
        synchronized(sessions) {
            generation.incrementAndGet()
            (gateway as? SessionCloudGateway)?.invalidate()
            mutableState.value = CloudConnectionState()
        }
    }
}
