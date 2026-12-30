package com.oneeone.intent.network

import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DayOfWeek
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.model.RuleExceptions
import com.oneeone.intent.model.TimeWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.util.UUID

/**
 * Optional real HTTP transport for the rules/compile and notifications/classify endpoints.
 *
 * This adapter is deliberately not the app default. The existing Mock gateway is used until a
 * real server has been wired and accepted; authentication endpoints in the current server
 * candidate do not implement the two phone-code methods, so those methods return a stable
 * non-retryable failure instead of pretending a real SMS login happened.
 *
 * The adapter sends only a generated request id and the endpoint fields. Classification text is
 * passed through [NotificationRedactor] before encoding. Redirects are not followed, so a bearer
 * token is never forwarded to another location. Error responses expose only a stable code,
 * retryability, request id and optional delta-seconds Retry-After value, never the server message.
 */
class HttpCloudGateway(
    baseUrl: String,
    private val bearerToken: String? = null,
    private val connectTimeoutMillis: Int = 3_000,
    private val readTimeoutMillis: Int = 5_000,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val requestIdFactory: () -> String = { UUID.randomUUID().toString() },
    private val redactor: NotificationRedactor = NotificationRedactor(),
) : CloudGateway {
    private val base = normalizeBaseUrl(baseUrl)

    init {
        require(connectTimeoutMillis > 0) { "connectTimeoutMillis must be positive" }
        require(readTimeoutMillis > 0) { "readTimeoutMillis must be positive" }
        require(bearerToken == null || '\r' !in bearerToken && '\n' !in bearerToken) {
            "bearerToken must be a single header value"
        }
    }

    override suspend fun compileRule(text: String, locale: String): CloudResult<RuleDraft> {
        val requestId = safeRequestId()
        if (text.isBlank() || text.length > MAX_RULE_TEXT || locale.isBlank() || locale.length > MAX_LOCALE) {
            return CloudResult.Failure("VALIDATION_ERROR", recoverable = false, requestId = requestId)
        }
        val body = JSONObject().put("text", text).put("locale", locale).toString()
        return when (val result = postEnvelope(PATH_COMPILE, body, requestId)) {
            is CloudResult.Failure -> result
            is CloudResult.Success -> try {
                CloudResult.Success(parseRuleDraft(result.value), result.requestId)
            } catch (_: Exception) {
                CloudResult.Failure("MODEL_OUTPUT_INVALID", recoverable = true, requestId = result.requestId)
            }
        }
    }

    override suspend fun classify(envelope: NotificationEnvelope): CloudResult<CloudClassification> {
        val requestId = safeRequestId()
        if (envelope.eventId.isBlank() || envelope.eventId.length > MAX_EVENT_ID ||
            envelope.packageName.isBlank() || envelope.packageName.length > MAX_PACKAGE_NAME ||
            envelope.channelId?.length?.let { it > MAX_CHANNEL_ID } == true
        ) {
            return CloudResult.Failure("VALIDATION_ERROR", recoverable = false, requestId = requestId)
        }
        val redacted = redactor.redact(envelope.title, envelope.content)
        val request = JSONObject()
            .put("eventId", envelope.eventId)
            .put("packageName", envelope.packageName)
            .put("title", redacted.title)
            .put("content", redacted.content)
        envelope.channelId?.let { request.put("channelId", it) }
        return when (val result = postEnvelope(PATH_CLASSIFY, request.toString(), requestId)) {
            is CloudResult.Failure -> result
            is CloudResult.Success -> try {
                CloudResult.Success(parseClassification(result.value), result.requestId)
            } catch (_: Exception) {
                CloudResult.Failure("MODEL_OUTPUT_INVALID", recoverable = true, requestId = result.requestId)
            }
        }
    }

    /** The current server candidate has no implemented phone-code endpoints. */
    override suspend fun requestLoginCode(phoneNumber: String): CloudResult<Unit> =
        CloudResult.Failure(AUTH_UNSUPPORTED, recoverable = false, requestId = safeRequestId())

    /** The current server candidate has no implemented phone-code endpoints. */
    override suspend fun loginWithCode(phoneNumber: String, code: String): CloudResult<String> =
        CloudResult.Failure(AUTH_UNSUPPORTED, recoverable = false, requestId = safeRequestId())

    private suspend fun postEnvelope(path: String, json: String, requestId: String): CloudResult<JSONObject> =
        withContext(ioDispatcher) {
            try {
                val response = exchange(path, json, requestId)
                parseEnvelope(response, requestId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SocketTimeoutException) {
                CloudResult.Failure("TIMEOUT", recoverable = true, requestId = requestId)
            } catch (_: IOException) {
                CloudResult.Failure("NETWORK_UNREACHABLE", recoverable = true, requestId = requestId)
            } catch (_: Exception) {
                CloudResult.Failure("INVALID_RESPONSE", recoverable = false, requestId = requestId)
            }
        }

    private fun exchange(path: String, json: String, requestId: String): RawResponse {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.doOutput = true
            connection.doInput = true
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("X-Request-Id", requestId)
            bearerToken?.takeIf { it.isNotBlank() }?.let {
                connection.setRequestProperty("Authorization", "Bearer $it")
            }
            val payload = json.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { readLimited(it) }
            return RawResponse(
                status = status,
                body = body,
                retryAfter = connection.getHeaderField("Retry-After"),
                headerRequestId = connection.getHeaderField("X-Request-Id"),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun parseEnvelope(response: RawResponse, generatedRequestId: String): CloudResult<JSONObject> {
        val envelope = response.body?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?: return fallbackHttpFailure(response, generatedRequestId)
        val requestId = (envelope.opt("requestId") as? String)?.takeIf { it.isNotBlank() }
            ?: response.headerRequestId?.takeIf { it.isNotBlank() }
            ?: generatedRequestId
        val retryAfter = parseRetryAfter(response.retryAfter)
        if (envelope.opt("schemaVersion") != SCHEMA_VERSION) {
            if (envelope.opt("schemaVersion") is String) {
                return CloudResult.Failure("SCHEMA_UNSUPPORTED", recoverable = false, requestId = requestId)
            }
            return fallbackHttpFailure(response, generatedRequestId)
        }
        val code = envelope.opt("code") as? String ?: return fallbackHttpFailure(response, generatedRequestId)
        if (response.status in 200..299 && code == "OK") {
            val data = envelope.opt("data") as? JSONObject
                ?: return CloudResult.Failure("INVALID_RESPONSE", recoverable = false, requestId = requestId)
            return CloudResult.Success(data, requestId)
        }
        if (code == "OK" || code !in KNOWN_ERROR_CODES) return fallbackHttpFailure(response, generatedRequestId)
        val recoverable = envelope.opt("retryable") as? Boolean ?: defaultRecoverable(code, response.status)
        return CloudResult.Failure(code, recoverable, requestId, retryAfter)
    }

    private fun fallbackHttpFailure(response: RawResponse, generatedRequestId: String): CloudResult.Failure {
        val code = when (response.status) {
            400 -> "VALIDATION_ERROR"
            401 -> "UNAUTHORIZED"
            403 -> "FORBIDDEN"
            408 -> "TIMEOUT"
            413 -> "CONTENT_TOO_LARGE"
            429 -> "RATE_LIMITED"
            503 -> "SERVICE_UNAVAILABLE"
            504 -> "TIMEOUT"
            in 500..599 -> "SERVICE_UNAVAILABLE"
            in 200..299 -> "INVALID_RESPONSE"
            else -> "HTTP_${response.status}"
        }
        val recoverable = response.status == 408 || response.status == 429 || response.status >= 500
        return CloudResult.Failure(
            code = code,
            recoverable = recoverable,
            requestId = response.headerRequestId?.takeIf { it.isNotBlank() } ?: generatedRequestId,
            retryAfterSeconds = parseRetryAfter(response.retryAfter),
        )
    }

    private fun parseRuleDraft(data: JSONObject): RuleDraft {
        val draft = data.opt("draft") as? JSONObject ?: throw IllegalArgumentException("missing draft")
        val timeWindow = optionalObject(draft, "timeWindow")?.let {
            TimeWindow(
                startMinute = requiredInt(it, "startMinute"),
                endMinute = requiredInt(it, "endMinute"),
                days = optionalStrings(it, "days").mapTo(linkedSetOf()) { DayOfWeek.valueOf(it) },
            )
        }
        val exceptions = optionalObject(draft, "exceptions")?.let {
            RuleExceptions(
                packageNames = optionalStrings(it, "packageNames"),
                keywords = optionalStrings(it, "keywords"),
                categories = optionalStrings(it, "categories").mapTo(linkedSetOf()) { NotificationCategory.valueOf(it) },
                titleKeywords = optionalStrings(it, "titleKeywords"),
            )
        } ?: RuleExceptions()
        val priority = requiredInt(draft, "priority")
        require(priority in 0..100) { "priority must be within 0..100" }
        return RuleDraft(
            name = requiredString(draft, "name"),
            packageNames = optionalStrings(draft, "packageNames"),
            keywords = optionalStrings(draft, "keywords"),
            categories = optionalStrings(draft, "categories").mapTo(linkedSetOf()) { NotificationCategory.valueOf(it) },
            action = DecisionAction.valueOf(requiredString(draft, "action")),
            priority = priority,
            confidence = ConfidenceLevel.valueOf(requiredString(draft, "confidence")),
            requiresConfirmation = requiredBoolean(draft, "requiresConfirmation"),
            timeWindow = timeWindow,
            exceptions = exceptions,
        )
    }

    private fun parseClassification(data: JSONObject): CloudClassification {
        val reasonCode = requiredString(data, "reasonCode")
        require(reasonCode in CLASSIFICATION_REASONS)
        val category = NotificationCategory.valueOf(requiredString(data, "category"))
        val risk = RiskLevel.valueOf(requiredString(data, "risk"))
        val confidence = ConfidenceLevel.valueOf(requiredString(data, "confidence"))
        val suggestedAction = DecisionAction.valueOf(requiredString(data, "suggestedAction"))
        val mustProtect = category == NotificationCategory.OTP ||
            category == NotificationCategory.FINANCE ||
            reasonCode.endsWith("_PROTECTED") ||
            risk == RiskLevel.HIGH || risk == RiskLevel.CRITICAL ||
            confidence == ConfidenceLevel.LOW
        require(!mustProtect || suggestedAction == DecisionAction.PROTECT) {
            "protected category, risk or confidence requires PROTECT"
        }
        return CloudClassification(
            category = category,
            risk = risk,
            confidence = confidence,
            suggestedAction = suggestedAction,
            reasonCode = reasonCode,
        )
    }

    private fun safeRequestId(): String =
        requestIdFactory().takeIf { it.matches(REQUEST_ID_PATTERN) } ?: UUID.randomUUID().toString()

    private data class RawResponse(
        val status: Int,
        val body: String?,
        val retryAfter: String?,
        val headerRequestId: String?,
    )

    private class InvalidResponseException : Exception()

    companion object {
        const val AUTH_UNSUPPORTED = "HTTP_AUTH_UNSUPPORTED"
        private const val SCHEMA_VERSION = "1.0"
        private const val PATH_COMPILE = "/api/v1/rules/compile"
        private const val PATH_CLASSIFY = "/api/v1/notifications/classify"
        private const val MAX_RULE_TEXT = 500
        private const val MAX_LOCALE = 20
        private const val MAX_EVENT_ID = 64
        private const val MAX_PACKAGE_NAME = 200
        private const val MAX_CHANNEL_ID = 100
        private const val MAX_RESPONSE_BYTES = 1_048_576
        private val REQUEST_ID_PATTERN = Regex("[A-Za-z0-9._-]{1,64}")
        private val KNOWN_ERROR_CODES = setOf(
            "VALIDATION_ERROR", "UNAUTHORIZED", "INVALID_CREDENTIALS", "FORBIDDEN",
            "USER_ALREADY_EXISTS", "RATE_LIMITED", "CONTENT_TOO_LARGE", "RULE_EXPRESSION_INVALID",
            "REDACTION_REQUIRED", "SCHEMA_UNSUPPORTED", "MODEL_TIMEOUT", "MODEL_OUTPUT_INVALID",
            "SERVICE_UNAVAILABLE", "INTERNAL_ERROR",
        )
        private val CLASSIFICATION_REASONS = setOf(
            "OTP_PROTECTED", "FINANCE_PROTECTED", "HUMAN_MESSAGE", "LOGISTICS",
            "PROMOTION", "UNKNOWN_PROTECTED",
        )

        private fun normalizeBaseUrl(value: String): String {
            val trimmed = value.trim().trimEnd('/')
            val uri = runCatching { URI(trimmed) }.getOrNull()
            require(uri != null && uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()) {
                "baseUrl must be an absolute http(s) URL"
            }
            require(uri.rawQuery == null && uri.rawFragment == null) {
                "baseUrl must not contain a query or fragment"
            }
            return trimmed
        }

        private fun readLimited(input: InputStream): String {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4_096)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_RESPONSE_BYTES) throw InvalidResponseException()
                output.write(buffer, 0, count)
            }
            return output.toString("UTF-8")
        }

        private fun parseRetryAfter(value: String?): Long? =
            value?.trim()?.toLongOrNull()?.takeIf { it >= 0 }

        private fun defaultRecoverable(code: String, status: Int): Boolean =
            code in setOf("RATE_LIMITED", "MODEL_TIMEOUT", "MODEL_OUTPUT_INVALID", "SERVICE_UNAVAILABLE") ||
                status == 408 || status >= 500

        private fun requiredString(obj: JSONObject, name: String): String {
            val value = obj.opt(name)
            require(value is String) { "$name must be a string" }
            return value
        }

        private fun requiredBoolean(obj: JSONObject, name: String): Boolean {
            val value = obj.opt(name)
            require(value is Boolean) { "$name must be a boolean" }
            return value
        }

        private fun requiredInt(obj: JSONObject, name: String): Int {
            val value = obj.opt(name) as? Number ?: throw IllegalArgumentException("$name must be a number")
            val longValue = value.toLong()
            require(value.toDouble() == longValue.toDouble()) { "$name must be an integer" }
            require(longValue in Int.MIN_VALUE..Int.MAX_VALUE) { "$name is outside Int range" }
            return longValue.toInt()
        }

        private fun optionalObject(obj: JSONObject, name: String): JSONObject? {
            val value = obj.opt(name) ?: return null
            if (value == JSONObject.NULL) return null
            require(value is JSONObject) { "$name must be an object" }
            return value
        }

        private fun optionalStrings(obj: JSONObject, name: String): Set<String> {
            val value = obj.opt(name) ?: return emptySet()
            if (value == JSONObject.NULL) return emptySet()
            require(value is JSONArray) { "$name must be an array" }
            return (0 until value.length()).mapTo(linkedSetOf()) { index ->
                val item = value.get(index)
                require(item is String) { "$name items must be strings" }
                item
            }
        }
    }
}
