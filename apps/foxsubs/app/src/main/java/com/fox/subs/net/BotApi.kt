package com.fox.subs.net

import com.google.gson.Gson
import com.google.gson.JsonParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Telegram Bot API client for the admin app: long-polling getUpdates shows
 * registered users, sendMessage delivers keys straight to their chats.
 */
object BotApi {

    private val gson = Gson()
    private const val CONNECT_TIMEOUT_MS = 15000

    data class BotInfo(val id: Long, val username: String)

    class TgUpdate {
        val update_id: Long = 0L
        val message: TgMessage? = null
    }

    class TgMessage {
        val message_id: Long = 0L
        val from: TgUser? = null
        val chat: TgChat? = null
        val date: Long = 0L
        val text: String? = null
    }

    class TgUser {
        val id: Long = 0L
        val is_bot: Boolean = false
        val username: String? = null
        val first_name: String? = null
        val last_name: String? = null
    }

    class TgChat {
        val id: Long = 0L
        val type: String? = null
        val username: String? = null
        val first_name: String? = null
        val last_name: String? = null
    }

    fun getMe(token: String): Result<BotInfo> {
        return call("getMe", token, null).map { json ->
            val obj = json.asJsonObject
            BotInfo(
                id = obj.get("id")?.asLong ?: 0L,
                username = obj.get("username")?.asString ?: "",
            )
        }
    }

    /**
     * Long polling: blocks up to [timeoutSec] seconds waiting for new
     * messages. [offset] is the last seen update_id; pass offset+1 next time.
     */
    fun getUpdates(token: String, offset: Long, timeoutSec: Int): Result<List<TgUpdate>> {
        val body = gson.toJson(
            mapOf(
                "offset" to offset,
                "timeout" to timeoutSec,
                "allowed_updates" to listOf("message"),
            )
        )
        return call("getUpdates", token, body, readTimeoutMs = (timeoutSec + 10) * 1000).map { json ->
            json.asJsonArray.mapNotNull { element ->
                runCatching { gson.fromJson(element, TgUpdate::class.java) }.getOrNull()
            }
        }
    }

    fun sendMessage(token: String, chatId: Long, text: String): Result<Unit> {
        val body = gson.toJson(mapOf("chat_id" to chatId, "text" to text))
        return call("sendMessage", token, body).map { }
    }

    private fun call(
        method: String,
        token: String,
        body: String?,
        readTimeoutMs: Int = 15000,
    ): Result<com.google.gson.JsonElement> {
        if (token.isBlank()) return Result.failure(IOException("Не задан токен бота"))
        return try {
            val connection = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = readTimeoutMs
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
                    Result.success(root.get("result") ?: com.google.gson.JsonNull.INSTANCE)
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
