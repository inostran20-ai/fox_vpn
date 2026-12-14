package com.fox.vpn.util

import java.util.Base64

/**
 * Lenient Base64 helpers: subscription payloads in the wild use standard,
 * URL-safe, padded and unpadded variants. java.util.Base64 also works in
 * JVM unit tests, unlike android.util.Base64.
 */
object Base64Utils {

    fun decode(input: String): ByteArray? {
        val cleaned = input.trim()
            .replace("\n", "")
            .replace("\r", "")
            .replace(" ", "")
        val padded = pad(cleaned)
        return runCatching { Base64.getUrlDecoder().decode(padded) }
            .recoverCatching { Base64.getMimeDecoder().decode(cleaned) }
            .getOrNull()
    }

    fun decodeToString(input: String): String? =
        decode(input)?.toString(Charsets.UTF_8)

    fun encode(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)

    fun encodeUrlSafe(bytes: ByteArray): String =
        Base64.getUrlEncoder().encodeToString(bytes)

    fun encodeString(text: String): String = encode(text.toByteArray(Charsets.UTF_8))

    private fun pad(value: String): String {
        if (value.contains("+") || value.contains("/")) return value
        val remainder = value.length % 4
        if (remainder == 0) return value
        return value + "=".repeat(4 - remainder)
    }
}
