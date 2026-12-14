package com.fox.vpn.net

import com.google.gson.Gson
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal Telegram Bot API client: getMe and sendMessage. Registration and
 * key delivery run through the bot, no separate server is required.
 */
object TgBotApi {

    private val gson = Gson()
    private const val TIMEOUT_MS = 15000

    data class BotInfo(val id: Long, val username: String)

    fun getMe(token: String): Result<BotInfo> {
        return call("getMe", token, null).map { json ->
            BotInfo(
                id = json.get("id")?.asLong ?: 0L,
                username = json.get("username")?.asString ?: "",
            )
        }
    }

    fun sendMessage(token: String, chatId: String, text: String): Result<Unit> {
        val body = gson.toJson(mapOf("chat_id" to chatId, "text" to text))
        return call("sendMessage", token, body).map { }
    }

    private fun call(method: String, token: String, body: String?): Result<com.google.gson.JsonObject> {
        if (token.isBlank()) return Result.failure(IOException("Не задан токен бота"))
        return try {
            val connection = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            try {
                val code = connection.responseCode
                val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val root = JsonParser.parseString(text).asJsonObject
                if (code in 200..299 && root.get("ok")?.asBoolean == true) {
                    Result.success(root.getAsJsonObject("result"))
                } else {
                    val description = root.get("description")?.asString ?: "HTTP $code"
                    Result.failure(IOException(description))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
