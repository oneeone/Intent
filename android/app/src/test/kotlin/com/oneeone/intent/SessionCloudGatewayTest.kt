package com.oneeone.intent

import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.AuthSession
import com.oneeone.intent.network.CloudClassification
import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.InMemoryAuthTokenStore
import com.oneeone.intent.network.MockCloudGateway
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionCloudGatewayTest {
    private fun session(token: String = "fixture-token", expires: Long = 10_000) =
        AuthSession(token, "Bearer", expires, "fixture", "USER")
    private val stores = InMemoryAuthTokenStore()
    private fun gateway(create: (String) -> CloudGateway) =
        SessionCloudGateway(stores, create, clock = { 1_000 })

    @Test fun defaultRuntimeUsesMock() {
        assertTrue(AppCloudRuntime(false, "http://10.0.2.2:8080").gateway is MockCloudGateway)
    }

    @Test fun missingSessionDoesNotContactServer() = runBlocking {
        var contacted = false
        val result = gateway { contacted = true; Stub() }.compileRule("test")
        assertEquals("AUTH_REQUIRED", (result as CloudResult.Failure).code)
        assertFalse(contacted)
    }

    @Test fun compilerAndClassificationUseTheSameCurrentToken() = runBlocking {
        stores.save(session())
        val tokens = mutableListOf<String>()
        val delegate = Stub()
        val gateway = gateway { tokens += it; delegate }
        assertTrue(gateway.compileRule("test") is CloudResult.Success)
        assertTrue(gateway.classify(envelope()) is CloudResult.Success)
        assertEquals(listOf("fixture-token", "fixture-token"), tokens)
        assertEquals(1, delegate.compiled)
        assertEquals(1, delegate.classified)
    }

    @Test fun expiredSessionIsClearedWithoutARequest() = runBlocking {
        stores.save(session(expires = 999))
        var contacted = false
        val result = gateway { contacted = true; Stub() }.classify(envelope())
        assertEquals("AUTH_REQUIRED", (result as CloudResult.Failure).code)
        assertNull(stores.current())
        assertFalse(contacted)
    }

    @Test fun unauthorizedResponseClearsTheCurrentSession() = runBlocking {
        stores.save(session())
        val result = gateway { Stub(CloudResult.Failure("UNAUTHORIZED", false)) }.compileRule("test")
        assertEquals("UNAUTHORIZED", (result as CloudResult.Failure).code)
        assertNull(stores.current())
    }

    @Test fun oldUnauthorizedResponseCannotEraseANewerSession() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        stores.save(session("old"))
        val gateway = gateway {
            object : Stub() {
                override suspend fun compileRule(text: String, locale: String): CloudResult<RuleDraft> {
                    started.complete(Unit)
                    release.await()
                    return CloudResult.Failure("UNAUTHORIZED", false)
                }
            }
        }
        val pending = async(start = CoroutineStart.UNDISPATCHED) { gateway.compileRule("test") }
        started.await()
        stores.save(session("new"))
        release.complete(Unit)
        assertEquals("AUTH_REQUIRED", (pending.await() as CloudResult.Failure).code)
        assertEquals("new", stores.current()?.token)
    }

    @Test fun phoneCodeLoginReportsItsUnsupportedBoundary() = runBlocking {
        val gateway = gateway { Stub() }
        assertEquals("HTTP_AUTH_UNSUPPORTED",
            (gateway.requestLoginCode("13800000000") as CloudResult.Failure).code)
        assertEquals("HTTP_AUTH_UNSUPPORTED",
            (gateway.loginWithCode("13800000000", "123456") as CloudResult.Failure).code)
    }

    @Test fun expiredSnapshotCannotInvalidateANewerConnection() = runBlocking {
        val expired = session("expired", 999)
        val newer = session("newer")
        var reads = 0
        var invalidated = 0
        val switchingStore = object : com.oneeone.intent.network.AuthTokenStore {
            override fun current() = if (reads++ == 0) expired else newer
            override fun clear() { fail("The newer session must be retained") }
            override fun save(session: AuthSession) = Unit
        }
        val gateway = SessionCloudGateway(switchingStore, { error("Must not contact server") },
            clock = { 1_000 }, onInvalidated = { invalidated += 1 })
        assertEquals("AUTH_REQUIRED", (gateway.compileRule("test") as CloudResult.Failure).code)
        assertEquals(0, invalidated)
    }

    private fun envelope() = NotificationEnvelope(
        eventId = "fixture-event", notificationKey = "fixture-key", packageName = "fixture.app",
        title = "fixture", content = "fixture", postedAtEpochMillis = 1,
    )

    private open class Stub(
        private val compiledResult: CloudResult<RuleDraft> = CloudResult.Success(RuleDraft(
            name = "fixture", action = com.oneeone.intent.model.DecisionAction.ARCHIVE,
            priority = 50, confidence = com.oneeone.intent.model.ConfidenceLevel.MEDIUM,
        ), "fixture-request"),
    ) : CloudGateway {
        var compiled = 0
        var classified = 0
        override suspend fun compileRule(text: String, locale: String): CloudResult<RuleDraft> {
            compiled += 1
            return compiledResult
        }
        override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
            classified += 1
            return MockCloudGateway().classify(envelope)
        }
        override suspend fun requestLoginCode(phoneNumber: String): CloudResult<Unit> = error("not used")
        override suspend fun loginWithCode(phoneNumber: String, code: String): CloudResult<String> = error("not used")
    }
}
