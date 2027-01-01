package com.oneeone.intent

import com.oneeone.intent.network.AuthSession
import com.oneeone.intent.network.CloudResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID

/** Uses D's existing username/password endpoints. No phone-code login is implied. */
internal class HttpDemoAuthClient(private val baseUrl: String) {
    suspend fun connect(username: String, password: String, register: Boolean): CloudResult<AuthSession> =
        withContext(Dispatchers.IO) {
            if (!username.matches(Regex("[A-Za-z0-9_.-]{3,32}")) || password.length !in 6..72) {
                return@withContext CloudResult.Failure("VALIDATION_ERROR", false)
            }
            val id = UUID.randomUUID().toString()
            val connection = URL(baseUrl.trimEnd('/') + "/api/v1/auth/" + if (register) "register" else "login")
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = 3_000
                connection.readTimeout = 5_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("X-Request-Id", id)
                connection.doOutput = true
                val body = JSONObject().put("username", username).put("password", password)
                    .toString().toByteArray(Charsets.UTF_8)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    return@withContext CloudResult.Failure(
                        when (status) {
                            401, 403 -> "UNAUTHORIZED"
                            409 -> "USER_EXISTS"
                            429 -> "RATE_LIMITED"
                            else -> if (status >= 500) "SERVICE_UNAVAILABLE" else "VALIDATION_ERROR"
                        }, status == 429 || status >= 500, id,
                    )
                }
                val bytes = connection.inputStream.use { stream ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(4096)
                    while (true) {
                        val count = stream.read(chunk)
                        if (count < 0) break
                        require(buffer.size() + count <= 65_536)
                        buffer.write(chunk, 0, count)
                    }
                    buffer.toByteArray()
                }
                val envelope = JSONObject(bytes.toString(Charsets.UTF_8))
                require(envelope.getString("schemaVersion") == "1.0" && envelope.getString("code") == "OK")
                val data = envelope.getJSONObject("data")
                val ttl = data.getLong("expiresIn")
                val token = data.getString("token")
                require(ttl in 1..2_592_000 && token.length in 1..8192 && '\r' !in token && '\n' !in token)
                require(data.getString("tokenType").equals("Bearer", ignoreCase = true))
                CloudResult.Success(
                    AuthSession(token, "Bearer", System.currentTimeMillis() + ttl * 1000,
                        data.getString("username"), data.getString("role")),
                    id,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SocketTimeoutException) {
                CloudResult.Failure("TIMEOUT", true, id)
            } catch (_: java.io.IOException) {
                CloudResult.Failure("NETWORK_UNREACHABLE", true, id)
            } catch (_: Exception) {
                CloudResult.Failure("INVALID_RESPONSE", false, id)
            } finally {
                connection.disconnect()
            }
        }
}
