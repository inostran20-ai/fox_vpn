package com.fox.subs.net

import com.fox.subs.model.Registration
import com.google.gson.Gson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Admin API client for the FoxSubs server: view registrations, issue keys.
 */
object AdminApi {

    private val gson = Gson()
    private const val TIMEOUT_MS = 15000

    fun normalizeServer(server: String): String = server.trim().trimEnd('/')

    data class IssuedKey(val key: String, val tgUsername: String, val expiresAt: Long)

    fun fetchRegistrations(server: String, token: String): Result<List<Registration>> {
        if (token.isBlank()) return Result.failure(IOException("Не задан админ-токен"))
        return try {
            val connection = request("$server/api/registrations", token)
            val (code, text) = read(connection)
            if (code !in 200..299) return Result.failure(IOException("HTTP $code: $text"))
            val parsed = gson.fromJson(text, RegistrationsResponse::class.java).registrations
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun issue(
        server: String,
        token: String,
        registrationId: String,
        payload: String,
        expiresAt: Long,
        note: String,
    ): Result<IssuedKey> {
        if (token.isBlank()) return Result.failure(IOException("Не задан админ-токен"))
        val body = gson.toJson(
            mapOf(
                "registration_id" to registrationId,
                "payload" to payload,
                "expires_at" to expiresAt,
                "note" to note,
            )
        )
        return try {
            val connection = request("$server/api/issue", token)
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val (code, text) = read(connection)
            if (code !in 200..299) return Result.failure(IOException("HTTP $code: $text"))
            val obj = gson.fromJson(text, IssuedResponse::class.java)
            Result.success(IssuedKey(obj.key, obj.tg_username, obj.expires_at))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun request(url: String, token: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("X-Admin-Token", token)
        connection.setRequestProperty("User-Agent", "FoxSubs/1.1")
        return connection
    }

    private fun read(connection: HttpURLConnection): Pair<Int, String> {
        return try {
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            code to text
        } finally {
            connection.disconnect()
        }
    }

    private class RegistrationsResponse {
        val registrations: List<Registration> = emptyList()
    }

    private class IssuedResponse {
        val key: String = ""
        val tg_username: String = ""
        val expires_at: Long = 0
    }
}
