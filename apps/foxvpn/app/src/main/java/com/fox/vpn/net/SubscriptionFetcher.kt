package com.fox.vpn.net

import com.fox.vpn.parser.ShareLinkParser
import com.fox.vpn.model.Profile
import com.fox.vpn.util.Base64Utils
import java.net.HttpURLConnection
import java.net.URL

object SubscriptionFetcher {

    data class Result(
        val profiles: List<Profile>,
        val error: String? = null,
    )

    fun fetch(url: String, timeoutMs: Int = 15000): Result {
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.setRequestProperty("User-Agent", "FoxVPN/1.0")
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    return Result(emptyList(), "HTTP $code")
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                Result(decodePayload(body))
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result(emptyList(), e.message ?: "network error")
        }
    }

    /** Subscription payloads are base64 (often URL-safe, unpadded) lists of share links. */
    fun decodePayload(body: String): List<Profile> {
        val direct = ShareLinkParser.parseMultiple(body)
        if (direct.isNotEmpty()) return direct
        val decoded = Base64Utils.decodeToString(body) ?: return emptyList()
        return ShareLinkParser.parseMultiple(decoded)
    }
}
