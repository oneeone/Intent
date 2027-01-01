package com.oneeone.intent

import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.AuthTokenStore
import com.oneeone.intent.network.CloudClassification
import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult

/** One session boundary for the page compiler and the system-notification router. */
internal class SessionCloudGateway(
    private val sessions: AuthTokenStore,
    private val create: (String) -> CloudGateway,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onInvalidated: () -> Unit = {},
    private val onCall: (String, CloudResult<*>) -> Unit = { _, _ -> },
) : CloudGateway {
    fun invalidate() {
        synchronized(sessions) {
            sessions.clear()
            onInvalidated()
        }
    }

    override suspend fun compileRule(text: String, locale: String): CloudResult<RuleDraft> =
        call("compile") { compileRule(text, locale) }

    override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> =
        call("classify") { classify(envelope) }

    private suspend fun <T> call(operation: String, block: suspend CloudGateway.() -> CloudResult<T>): CloudResult<T> {
        val snapshot = synchronized(sessions) { sessions.current() }
        if (snapshot == null || snapshot.isExpired(clock())) {
            if (snapshot != null) {
                synchronized(sessions) {
                    if (sessions.current() === snapshot) {
                        sessions.clear()
                        onInvalidated()
                    }
                }
            }
            return CloudResult.Failure("AUTH_REQUIRED", true).also { onCall(operation, it) }
        }
        val response = create(snapshot.token).block()
        val result = synchronized(sessions) {
            when {
                // An account switch, logout or a new connection happened while this call was suspended.
                sessions.current() !== snapshot -> CloudResult.Failure("AUTH_REQUIRED", true)
                response is CloudResult.Failure && response.code in setOf("UNAUTHORIZED", "AUTH_REQUIRED", "TOKEN_EXPIRED") -> {
                    sessions.clear()
                    onInvalidated()
                    response
                }
                else -> response
            }
        }
        onCall(operation, result)
        return result
    }

    override suspend fun requestLoginCode(phoneNumber: String): CloudResult<Unit> =
        CloudResult.Failure("HTTP_AUTH_UNSUPPORTED", false)

    override suspend fun loginWithCode(phoneNumber: String, code: String): CloudResult<String> =
        CloudResult.Failure("HTTP_AUTH_UNSUPPORTED", false)
}
