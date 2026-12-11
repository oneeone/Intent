package com.oneeone.intent.network

/** 与具体 HTTP 库解耦的最小请求抽象，便于先固化鉴权行为，再接入 OkHttp/Retrofit。 */
data class CloudRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)

data class CloudResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
)

interface CloudTransport {
    suspend fun execute(request: CloudRequest): CloudResponse
}

/**
 * 统一为云端请求注入 `Authorization: Bearer <token>`。
 *
 * 规则：
 * - 调用方已显式设置 Authorization 时不覆盖；
 * - 本地会话已过期时不注入，并清除过期会话；
 * - 服务端返回 401 时清除会话，交由上层引导重新登录，不自动重试。
 */
class AuthorizedCloudTransport(
    private val delegate: CloudTransport,
    private val tokenStore: AuthTokenStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : CloudTransport {

    override suspend fun execute(request: CloudRequest): CloudResponse {
        val stored = tokenStore.current()
        val session = stored?.takeUnless { it.isExpired(clock()) }
        if (stored != null && session == null) {
            tokenStore.clear()
        }

        val authorized = when {
            hasHeader(request.headers, AUTHORIZATION_HEADER) -> request
            session == null -> request
            else -> request.copy(
                headers = request.headers +
                    (AUTHORIZATION_HEADER to "${session.tokenType} ${session.token}"),
            )
        }

        val response = delegate.execute(authorized)
        if (response.statusCode == HTTP_UNAUTHORIZED) {
            tokenStore.clear()
        }
        return response
    }

    /** HTTP 头名称不区分大小写；调用方以 authorization/AUTHORIZATION 等形式提供时同样视为已显式设置。 */
    private fun hasHeader(headers: Map<String, String>, name: String): Boolean =
        headers.keys.any { it.equals(name, ignoreCase = true) }

    companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
        const val HTTP_UNAUTHORIZED = 401
    }
}
