package com.fox.subs.parser

import java.net.URLDecoder
import java.util.Base64

/**
 * Lightweight helpers for VPN share URIs (vless://, ss://, vmess://, trojan://).
 * The admin app only needs to validate, list and forward these URIs inside
 * subscription payloads; full parsing lives in the Fox VPN client.
 */
object ShareUriUtils {

    val SUPPORTED_SCHEMES = listOf("vless", "vmess", "ss", "trojan")

    fun isSupported(uri: String): Boolean {
        val lower = uri.trim().lowercase()
        return SUPPORTED_SCHEMES.any { lower.startsWith("$it://") }
    }

    /** Extracts supported URIs from free text or a base64 subscription payload. */
    fun extractUris(text: String): List<String> {
        val direct = URI_REGEX.findAll(text)
            .map { it.value.trim() }
            .filter { isSupported(it) }
            .toList()
        if (direct.isNotEmpty()) return direct

        val cleaned = text.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        if (cleaned.length < 8) return emptyList()
        val padded = pad(cleaned)
        val decoded = runCatching { Base64.getMimeDecoder().decode(padded) }
            .map { String(it, Charsets.UTF_8) }
            .getOrNull() ?: return emptyList()
        return URI_REGEX.findAll(decoded)
            .map { it.value.trim() }
            .filter { isSupported(it) }
            .toList()
    }

    private val URI_REGEX = Regex("""(?:vless|vmess|ss|trojan)://\S+""", RegexOption.IGNORE_CASE)

    fun displayName(uri: String): String {
        val body = uri.trim().substringAfter("://")
        val fragment = body.substringAfter('#', "")
        if (fragment.isNotBlank()) {
            return try {
                URLDecoder.decode(fragment, Charsets.UTF_8)
            } catch (_: Exception) {
                fragment
            }
        }
        val authority = body.substringBefore('?').substringBefore('/')
        val host = authority.substringAfterLast('@')
        return host.ifBlank { uri.take(24) }
    }

    fun scheme(uri: String): String =
        uri.trim().substringBefore("://").lowercase()

    private fun pad(value: String): String {
        if (value.contains("+") || value.contains("/")) return value
        val remainder = value.length % 4
        if (remainder == 0) return value
        return value + "=".repeat(4 - remainder)
    }
}
