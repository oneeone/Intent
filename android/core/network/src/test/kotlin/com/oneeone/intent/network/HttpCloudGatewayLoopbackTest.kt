package com.oneeone.intent.network

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.RuleDraft
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Real socket loopback tests against the response shapes served by D's local-demo contract.
 * These tests prove the Android adapter serialization/transport boundary only. They do not claim
 * that an Android device has reached a running Spring server or that a real model was invoked.
 */
class HttpCloudGatewayLoopbackTest {
    private val servers = mutableListOf<LoopbackHttpServer>()

    @After
    fun stopServers() {
        servers.forEach { it.close() }
        servers.clear()
    }

    @Test
    fun compileUsesRealHttpJsonBearerAndParsesEveryDraftField() = runBlocking {
        val captured = AtomicReference<CapturedRequest?>()
        val server = serve(200, compileResponse()) { captured.set(it) }
        val gateway = gateway(server, token = "loopback-token", requestId = "req-compile-001")

        val result = gateway.compileRule("验证码通知请重点提醒我", "zh-CN")

        assertTrue(result.toString(), result is CloudResult.Success)
        result as CloudResult.Success<RuleDraft>
        assertEquals("server-echo-compile-001", result.requestId)
        val draft = result.value
        assertEquals("重要验证码提醒", draft.name)
        assertEquals(setOf("com.example.bank", "com.example.chat"), draft.packageNames)
        assertEquals(setOf("验证码", "重要"), draft.keywords)
        assertEquals(setOf(NotificationCategory.OTP, NotificationCategory.FINANCE), draft.categories)
        assertEquals(DecisionAction.ALERT, draft.action)
        assertEquals(80, draft.priority)
        assertEquals(ConfidenceLevel.HIGH, draft.confidence)
        assertTrue(draft.requiresConfirmation)
        assertEquals(1320, draft.timeWindow?.startMinute)
        assertEquals(420, draft.timeWindow?.endMinute)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), draft.timeWindow?.days)
        assertEquals(setOf("com.example.chat"), draft.exceptions.packageNames)
        assertEquals(setOf("家人"), draft.exceptions.keywords)
        assertEquals(setOf(NotificationCategory.HUMAN_MESSAGE), draft.exceptions.categories)
        assertEquals(setOf("妈妈"), draft.exceptions.titleKeywords)

        val request = requireNotNull(captured.get())
        assertEquals("POST", request.method)
        assertEquals("/api/v1/rules/compile", request.path)
        assertEquals("application/json", request.headers["accept"])
        assertEquals("application/json; charset=utf-8", request.headers["content-type"])
        assertEquals("Bearer loopback-token", request.headers["authorization"])
        assertEquals("req-compile-001", request.headers["x-request-id"])
        val body = JSONObject(request.body)
        assertEquals("验证码通知请重点提醒我", body.getString("text"))
        assertEquals("zh-CN", body.getString("locale"))
        assertEquals(setOf("text", "locale"), body.keys().asSequence().toSet())
    }

    @Test
    fun classifyRedactsSensitiveTextBeforeSendingAndMapsTheSuggestion() = runBlocking {
        val captured = AtomicReference<CapturedRequest?>()
        val server = serve(200, classifyResponse()) { captured.set(it) }
        val gateway = gateway(server, requestId = "req-classify-001")
        val envelope = NotificationEnvelope(
            eventId = "evt-001",
            notificationKey = "android|sensitive-source-key",
            packageName = "com.example.bank",
            channelId = "sms-high",
            postedAtEpochMillis = 1234,
            title = "安全验证 验证码：123456",
            content = "手机号 13800138000，银行卡 6222021234567890123，金额 ¥888.00",
            categoryHint = NotificationCategory.OTP,
        )

        val result = gateway.classify(envelope)

        assertTrue(result.toString(), result is CloudResult.Success)
        result as CloudResult.Success<CloudClassification>
        assertEquals("server-echo-classify-001", result.requestId)
        assertEquals(NotificationCategory.FINANCE, result.value.category)
        assertEquals(RiskLevel.CRITICAL, result.value.risk)
        assertEquals(ConfidenceLevel.HIGH, result.value.confidence)
        assertEquals(DecisionAction.PROTECT, result.value.suggestedAction)
        assertEquals("FINANCE_PROTECTED", result.value.reasonCode)

        val request = requireNotNull(captured.get())
        assertEquals("/api/v1/notifications/classify", request.path)
        val body = JSONObject(request.body)
        assertEquals("evt-001", body.getString("eventId"))
        assertEquals("com.example.bank", body.getString("packageName"))
        assertEquals("sms-high", body.getString("channelId"))
        assertEquals("安全验证 [OTP]", body.getString("title"))
        assertEquals("手机号 [PHONE]，银行卡 [BANK_CARD]，金额 [AMOUNT]", body.getString("content"))
        assertEquals(setOf("eventId", "packageName", "title", "content", "channelId"), body.keys().asSequence().toSet())
        for (privateValue in listOf("123456", "13800138000", "6222021234567890123", "888.00")) {
            assertFalse("request leaked $privateValue", request.body.contains(privateValue))
        }
        assertFalse(request.body.contains("android|sensitive-source-key"))
        assertNull(request.headers["authorization"])
    }

    @Test
    fun rateLimitPreservesStableFailureCodeRetryAfterAndRequestIdentity() = runBlocking {
        val server = serve(
            429,
            """{"code":"RATE_LIMITED","message":"private upstream detail","requestId":"srv-429","retryable":true,"schemaVersion":"1.0"}""",
            mapOf("Retry-After" to "7", "X-Request-Id" to "header-429"),
        )
        val result = gateway(server, requestId = "generated-429").compileRule("验证码提醒", "zh-CN")

        assertTrue(result is CloudResult.Failure)
        result as CloudResult.Failure
        assertEquals("RATE_LIMITED", result.code)
        assertTrue(result.recoverable)
        assertEquals("srv-429", result.requestId)
        assertEquals(7L, result.retryAfterSeconds)
        assertFalse(result.toString().contains("private upstream detail"))
    }

    @Test
    fun invalidModelPayloadIsRejectedLocallyInsteadOfReturnedAsSuggestion() = runBlocking {
        val server = serve(
            200,
            """{"code":"OK","message":"成功","requestId":"bad-model","data":{"category":"OTP","risk":"CRITICAL","confidence":"HIGH","suggestedAction":"ARCHIVE","reasonCode":"PROMOTION"},"retryable":false,"schemaVersion":"1.0"}""",
        )
        val result = gateway(server, requestId = "req-invalid-model").classify(envelope())

        assertTrue(result is CloudResult.Failure)
        result as CloudResult.Failure
        assertEquals("MODEL_OUTPUT_INVALID", result.code)
        assertTrue(result.recoverable)
        assertEquals("bad-model", result.requestId)
    }

    @Test
    fun malformedOrProxyErrorResponseFallsBackToFixedCodesWithoutRawBody() = runBlocking {
        val malformed = serve(200, "not-json-private-marker")
        val invalid = gateway(malformed, requestId = "req-invalid-response").compileRule("验证码提醒", "zh-CN")
        assertTrue(invalid is CloudResult.Failure)
        invalid as CloudResult.Failure
        assertEquals("INVALID_RESPONSE", invalid.code)
        assertFalse(invalid.recoverable)
        assertEquals("req-invalid-response", invalid.requestId)
        assertFalse(invalid.toString().contains("private-marker"))

        val proxy = serve(
            503,
            "upstream proxy unavailable: private-marker",
            mapOf("Retry-After" to "12", "X-Request-Id" to "proxy-request"),
        )
        val unavailable = gateway(proxy, requestId = "req-proxy").classify(envelope())
        assertTrue(unavailable is CloudResult.Failure)
        unavailable as CloudResult.Failure
        assertEquals("SERVICE_UNAVAILABLE", unavailable.code)
        assertTrue(unavailable.recoverable)
        assertEquals("proxy-request", unavailable.requestId)
        assertEquals(12L, unavailable.retryAfterSeconds)
        assertFalse(unavailable.toString().contains("private-marker"))
    }

    @Test
    fun serverAuthenticationFailureIsNotRetriedOrTurnedIntoASuccess() = runBlocking {
        val server = serve(
            401,
            """{"code":"UNAUTHORIZED","message":"detail not exposed","requestId":"auth-401","retryable":false,"schemaVersion":"1.0"}""",
            // D's RequestIdFilter always exposes the server id as a response header as well.
            // On the desktop JVM a 401 may not expose its error body through HttpURLConnection.
            headers = mapOf("X-Request-Id" to "auth-401"),
        )
        val result = gateway(server, requestId = "req-no-token").compileRule("验证码提醒", "zh-CN")

        assertTrue(result is CloudResult.Failure)
        result as CloudResult.Failure
        assertEquals("UNAUTHORIZED", result.code)
        assertFalse(result.recoverable)
        assertEquals("auth-401", result.requestId)
        assertNull(result.retryAfterSeconds)
    }

    @Test
    fun transportTimeoutAndUnreachablePeerUseDistinctRecoverableCodes() = runBlocking {
        val slow = serve(200, compileResponse(), delayMillis = 450)
        val timedOut = gateway(slow, requestId = "req-timeout", readTimeoutMillis = 120)
            .compileRule("验证码提醒", "zh-CN")
        assertTrue(timedOut is CloudResult.Failure)
        timedOut as CloudResult.Failure
        assertEquals("TIMEOUT", timedOut.code)
        assertTrue(timedOut.recoverable)
        assertEquals("req-timeout", timedOut.requestId)

        val closedPort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val refused = HttpCloudGateway(
            baseUrl = "http://127.0.0.1:$closedPort",
            connectTimeoutMillis = 500,
            readTimeoutMillis = 500,
            requestIdFactory = { "req-unreachable" },
        ).classify(envelope())
        assertTrue(refused is CloudResult.Failure)
        refused as CloudResult.Failure
        assertEquals("NETWORK_UNREACHABLE", refused.code)
        assertTrue(refused.recoverable)
        assertEquals("req-unreachable", refused.requestId)
    }

    @Test
    fun invalidLocalInputAndUnsupportedPhoneAuthNeverOpenAConnection() = runBlocking {
        val hits = AtomicInteger()
        val server = serve(200, compileResponse()) { hits.incrementAndGet() }
        val gateway = gateway(server, requestId = "req-local")

        val blankRule = gateway.compileRule(" ", "zh-CN") as CloudResult.Failure
        assertEquals("VALIDATION_ERROR", blankRule.code)
        assertFalse(blankRule.recoverable)
        val longEvent = gateway.classify(envelope().copy(eventId = "e".repeat(65))) as CloudResult.Failure
        assertEquals("VALIDATION_ERROR", longEvent.code)
        val code = gateway.requestLoginCode("13800138000") as CloudResult.Failure
        val login = gateway.loginWithCode("13800138000", "123456") as CloudResult.Failure
        assertEquals(HttpCloudGateway.AUTH_UNSUPPORTED, code.code)
        assertEquals(HttpCloudGateway.AUTH_UNSUPPORTED, login.code)
        assertFalse(code.recoverable)
        assertEquals(0, hits.get())
    }

    private fun gateway(
        server: LoopbackHttpServer,
        token: String? = null,
        requestId: String,
        readTimeoutMillis: Int = 3_000,
    ) = HttpCloudGateway(
        baseUrl = "http://127.0.0.1:${server.port}/",
        bearerToken = token,
        connectTimeoutMillis = 1_500,
        readTimeoutMillis = readTimeoutMillis,
        requestIdFactory = { requestId },
    )

    private fun serve(
        status: Int,
        body: String,
        headers: Map<String, String> = emptyMap(),
        delayMillis: Long = 0,
        onRequest: (CapturedRequest) -> Unit = {},
    ): LoopbackHttpServer {
        val server = LoopbackHttpServer(status, body, headers, delayMillis, onRequest)
        servers += server
        return server
    }

    private fun envelope() = NotificationEnvelope(
        eventId = "evt-001",
        notificationKey = "android|demo-key",
        packageName = "com.example.bank",
        postedAtEpochMillis = 1234,
        title = "安全验证",
        content = "您的验证码为 [OTP]",
    )

    private fun compileResponse() = """
        {
          "code":"OK","message":"成功","requestId":"server-echo-compile-001",
          "data":{
            "draft":{
              "name":"重要验证码提醒",
              "packageNames":["com.example.bank","com.example.chat"],
              "keywords":["验证码","重要"],
              "categories":["OTP","FINANCE"],
              "action":"ALERT","priority":80,"confidence":"HIGH","requiresConfirmation":true,
              "timeWindow":{"startMinute":1320,"endMinute":420,"days":["MONDAY","SUNDAY"]},
              "exceptions":{
                "packageNames":["com.example.chat"],"keywords":["家人"],
                "categories":["HUMAN_MESSAGE"],"titleKeywords":["妈妈"]
              }
            },
            "warnings":["保存前必须由用户确认"],
            "modelProfile":{"provider":"mock","modelId":"intent-mock-1","promptVersion":"prompt-v1","schemaVersion":"1.0"}
          },
          "retryable":false,"schemaVersion":"1.0"
        }
    """.trimIndent()

    private fun classifyResponse() = """
        {
          "code":"OK","message":"成功","requestId":"server-echo-classify-001",
          "data":{
            "category":"FINANCE","risk":"CRITICAL","confidence":"HIGH",
            "suggestedAction":"PROTECT","reasonCode":"FINANCE_PROTECTED",
            "modelProfile":{"provider":"mock","modelId":"intent-mock-1"}
          },
          "retryable":false,"schemaVersion":"1.0"
        }
    """.trimIndent()

    private data class CapturedRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    /**
     * Minimal HTTP/1.1 responder on java.base sockets. Android local unit tests compile against
     * android.jar rather than the JDK's jdk.httpserver module, so com.sun.net.httpserver is not
     * available there. One request per connection is enough for this loopback contract fixture.
     */
    private class LoopbackHttpServer(
        private val status: Int,
        private val body: String,
        private val headers: Map<String, String>,
        private val delayMillis: Long,
        private val onRequest: (CapturedRequest) -> Unit,
    ) {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val workers = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "http-cloud-gateway-loopback").apply { isDaemon = true }
        }
        private val acceptor = Thread {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    workers.execute { respond(client) }
                } catch (_: IOException) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
        val port: Int get() = socket.localPort

        private fun respond(client: Socket) {
            try {
                client.use { connection ->
                    val input = BufferedInputStream(connection.getInputStream())
                    val requestLine = readLine(input) ?: return
                    val parts = requestLine.split(' ')
                    val receivedHeaders = linkedMapOf<String, String>()
                    while (true) {
                        val line = readLine(input) ?: break
                        if (line.isEmpty()) break
                        val colon = line.indexOf(':')
                        if (colon > 0) {
                            receivedHeaders[line.substring(0, colon).trim().lowercase()] =
                                line.substring(colon + 1).trim()
                        }
                    }
                    val length = receivedHeaders["content-length"]?.toIntOrNull() ?: 0
                    val bytes = ByteArray(length)
                    var offset = 0
                    while (offset < length) {
                        val count = input.read(bytes, offset, length - offset)
                        if (count < 0) break
                        offset += count
                    }
                    onRequest(
                        CapturedRequest(
                            method = parts.getOrElse(0) { "" },
                            path = parts.getOrElse(1) { "" }.substringBefore('?'),
                            headers = receivedHeaders,
                            body = bytes.copyOf(offset).toString(Charsets.UTF_8),
                        ),
                    )
                    if (delayMillis > 0) Thread.sleep(delayMillis)
                    val responseBody = body.toByteArray(Charsets.UTF_8)
                    val responseHeaders = buildString {
                        append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        headers.forEach { (name, value) -> append(name).append(": ").append(value).append("\r\n") }
                        append("Content-Length: ").append(responseBody.size).append("\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    val output = connection.getOutputStream()
                    output.write(responseHeaders.toByteArray(Charsets.US_ASCII))
                    output.write(responseBody)
                    output.flush()
                }
            } catch (_: Exception) {
                // The timeout test closes the client before the delayed response is written.
            }
        }

        private fun readLine(input: InputStream): String? {
            val line = StringBuilder()
            while (true) {
                val next = input.read()
                if (next < 0) return line.takeIf { it.isNotEmpty() }?.toString()
                if (next == '\n'.code) return line.toString().trimEnd('\r')
                line.append(next.toChar())
                if (line.length > 16_384) throw IOException("header line too large")
            }
        }

        private fun reason(code: Int): String = when (code) {
            200 -> "OK"
            401 -> "Unauthorized"
            429 -> "Too Many Requests"
            503 -> "Service Unavailable"
            else -> "Response"
        }

        fun close() {
            runCatching { socket.close() }
            workers.shutdownNow()
            workers.awaitTermination(1, TimeUnit.SECONDS)
            acceptor.interrupt()
        }
    }
}
