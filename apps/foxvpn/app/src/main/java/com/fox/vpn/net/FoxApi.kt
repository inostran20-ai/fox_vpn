package com.fox.vpn.net

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client for the FoxSubs server: registration by Telegram username and
 * subscription lookup by the key issued by the administrator.
 */
object FoxApi {

    private const val TIMEOUT_MS = 15000

    fun normalizeServer(server: String): String = server.trim().trimEnd('/')

    /** POST /api/register — returns the registration status ("pending"). */
    fun register(server: String, tgUsername: String, device: String): Result<String> {
        val body = """
            {"tg_username":${json(tgUsername)},"device":${json(device)}}
        """.trimIndent()
        return postJson("$server/api/register", body)
    }

    /** GET /sub/{key} — raw payload text: "vless://...; vless://...". */
    fun fetchSubscriptionByKey(server: String, key: String): Result<String> {
        val url = "$server/sub/${URLEncoder.encode(key.trim().uppercase(), Charsets.UTF_8)}"
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "FoxVPN/1.1")
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    return Result.failure(IOException("HTTP $code"))
                }
                Result.success(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postJson(url: String, body: String): Result<String> = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("User-Agent", "FoxVPN/1.1")
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        try {
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code in 200..299) Result.success(text) else Result.failure(IOException("HTTP $code: $text"))
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun json(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        return "\"$escaped\""
    }
}
