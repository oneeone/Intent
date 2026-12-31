package com.oneeone.intent.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorizedCloudTransportTest {
    private val tokenStore = InMemoryAuthTokenStore()
    private val transport = RecordingTransport()
    private val clock = { 1_000_000L }
    private val authorizedTransport = AuthorizedCloudTransport(transport, tokenStore, clock)

    @Test
    fun `injects bearer token into cloud request`() {
        tokenStore.save(session(expiresAtMillis = 2_000_000L))

        runBlocking {
            authorizedTransport.execute(CloudRequest("POST", "/api/v1/rules/compile"))
        }

        assertEquals(
            "Bearer token-1",
            transport.lastRequest?.headers?.get(AuthorizedCloudTransport.AUTHORIZATION_HEADER),
        )
    }

    @Test
    fun `does not override caller supplied authorization header`() {
        tokenStore.save(session(expiresAtMillis = 2_000_000L))

        runBlocking {
            authorizedTransport.execute(
                CloudRequest(
                    method = "POST",
                    path = "/api/v1/rules/compile",
                    headers = mapOf(AuthorizedCloudTransport.AUTHORIZATION_HEADER to "Bearer caller"),
                ),
            )
        }

        assertEquals(
            "Bearer caller",
            transport.lastRequest?.headers?.get(AuthorizedCloudTransport.AUTHORIZATION_HEADER),
        )
    }

    @Test
    fun `does not override lowercase authorization header`() {
        tokenStore.save(session(expiresAtMillis = 2_000_000L))

        runBlocking {
            authorizedTransport.execute(
                CloudRequest(
                    method = "POST",
                    path = "/api/v1/rules/compile",
                    headers = mapOf("authorization" to "Bearer caller"),
                ),
            )
        }

        val headers = transport.lastRequest?.headers ?: emptyMap()
        assertEquals("Bearer caller", headers["authorization"])
        assertFalse(headers.containsKey(AuthorizedCloudTransport.AUTHORIZATION_HEADER))
    }

    @Test
    fun `does not inject expired token and clears it`() {
        tokenStore.save(session(expiresAtMillis = 999_999L))

        runBlocking {
            authorizedTransport.execute(CloudRequest("POST", "/api/v1/rules/compile"))
        }

        assertFalse(
            transport.lastRequest?.headers
                ?.containsKey(AuthorizedCloudTransport.AUTHORIZATION_HEADER) ?: false,
        )
        assertNull(tokenStore.current())
    }

    @Test
    fun `clears session when server returns unauthorized`() {
        tokenStore.save(session(expiresAtMillis = 2_000_000L))
        transport.response = CloudResponse(statusCode = 401, body = """{"code":"UNAUTHORIZED"}""")

        runBlocking {
            authorizedTransport.execute(CloudRequest("POST", "/api/v1/rules/compile"))
        }

        assertNull(tokenStore.current())
    }

    @Test
    fun `keeps session on success`() {
        tokenStore.save(session(expiresAtMillis = 2_000_000L))

        runBlocking {
            authorizedTransport.execute(CloudRequest("POST", "/api/v1/rules/compile"))
        }

        assertTrue(tokenStore.current() != null)
    }

    private fun session(expiresAtMillis: Long) = AuthSession(
        token = "token-1",
        tokenType = "Bearer",
        expiresAtMillis = expiresAtMillis,
        username = "alice",
        role = "USER",
    )

    private class RecordingTransport(
        var response: CloudResponse = CloudResponse(statusCode = 200, body = "{}"),
    ) : CloudTransport {
        var lastRequest: CloudRequest? = null
            private set

        override suspend fun execute(request: CloudRequest): CloudResponse {
            lastRequest = request
            return response
        }
    }
}
