package com.fox.subs.sub

import com.google.gson.Gson
import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Self-contained subscription key: the whole payload is packed inside the
 * key, so the client decodes it locally and no lookup server is needed.
 *
 * Format: FOX1-<base64url(deflate(json))> where
 * json = {"v":1,"n":name,"e":expiresAtMs,"p":payload}
 */
object KeyCodec {

    private const val PREFIX = "FOX1-"
    private val gson = Gson()

    data class DecodedKey(val payload: String, val name: String, val expiresAt: Long)

    fun encode(payload: String, name: String, expiresAt: Long): String {
        val json = gson.toJson(
            mapOf("v" to 1, "n" to name, "e" to expiresAt, "p" to payload)
        )
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(deflate(json.toByteArray(Charsets.UTF_8)))
    }

    fun decode(raw: String): Result<DecodedKey> = runCatching {
        val compact = raw.trim().replace("\n", "").replace("\r", "").replace(" ", "")
        val body = if (compact.length >= PREFIX.length && compact.slice(0 until PREFIX.length).equals(PREFIX, ignoreCase = true)) {
            compact.substring(PREFIX.length)
        } else {
            compact
        }
        if (body.isBlank()) error("Пустой ключ")
        val json = inflate(Base64.getUrlDecoder().decode(body))
        val obj = JsonParser.parseString(json).asJsonObject
        DecodedKey(
            payload = obj.get("p")?.takeIf { !it.isJsonNull }?.asString ?: "",
            name = obj.get("n")?.takeIf { !it.isJsonNull }?.asString ?: "",
            expiresAt = obj.get("e")?.takeIf { !it.isJsonNull }?.asLong ?: 0L,
        )
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer))
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun inflate(data: ByteArray): String {
        val inflater = Inflater(true)
        inflater.setInput(data)
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        try {
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && inflater.needsInput()) error("Ключ обрезан")
                out.write(buffer, 0, n)
            }
        } finally {
            inflater.end()
        }
        return out.toString("UTF-8")
    }
}
