package com.oneeone.intent.network

/**
 * 云端登录会话。`expiresAtMillis` 由登录响应的 `expiresIn`（秒）换算得到，
 * 注入前先判断是否已过期，避免继续携带失效令牌。
 */
data class AuthSession(
    val token: String,
    val tokenType: String = "Bearer",
    val expiresAtMillis: Long,
    val username: String,
    val role: String,
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis >= expiresAtMillis
}

/** 端侧令牌存储。真实实现应使用 Android Keystore / EncryptedSharedPreferences，且不写日志。 */
interface AuthTokenStore {
    fun save(session: AuthSession)
    fun current(): AuthSession?
    fun clear()
}

class InMemoryAuthTokenStore : AuthTokenStore {
    @Volatile
    private var session: AuthSession? = null

    override fun save(session: AuthSession) {
        this.session = session
    }

    override fun current(): AuthSession? = session

    override fun clear() {
        session = null
    }
}
