package com.fox.vpn.parser

import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import com.fox.vpn.util.Base64Utils
import java.net.URLDecoder
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Parses share links: vless://, ss://, vmess://, trojan://.
 *
 * Supported shapes follow the de-facto share-link format used by popular
 * clients (v2rayNG, Hiddify, Nekoray): userinfo@host:port?params#name,
 * full-base64 for ss:// and vmess:// payloads.
 */
object ShareLinkParser {

    private val SUPPORTED_SCHEMES = VpnProtocol.entries.map { it.scheme }

    fun parse(raw: String): Profile? {
        val text = raw.trim()
        val scheme = text.substringBefore("://").lowercase()
        val protocol = VpnProtocol.fromScheme(scheme) ?: return null
        return try {
            when (protocol) {
                VpnProtocol.VLESS -> parseVless(text)
                VpnProtocol.TROJAN -> parseTrojan(text)
                VpnProtocol.SHADOWSOCKS -> parseShadowsocks(text)
                VpnProtocol.VMESS -> parseVmess(text)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseMultiple(raw: String): List<Profile> {
        val results = mutableListOf<Profile>()

        val decodedBulk = Base64Utils.decodeToString(raw.trim())
        val text = decodedBulk?.takeIf { looksLikeShareList(it) } ?: raw
        // Subscriptions may separate configs with newlines or semicolons:
        // "vless://...; vless://..." (FoxSubs issues keys in this format).
        val candidates = text.split(Regex("[\\r\\n;]+"))
            .map { it.trim() }
            .filter { SUPPORTED_SCHEMES.any { s -> it.lowercase().startsWith("$s://") } }
        if (candidates.isEmpty()) {
            parse(raw)?.let { results.add(it) }
            return results
        }
        for (candidate in candidates) {
            parse(candidate)?.let { results.add(it) }
        }
        return results.distinctBy { it.idempotencyKey() }
    }

    private fun Profile.idempotencyKey(): String = "$protocol|$address|$port|$secret|$name"

    private fun looksLikeShareList(text: String): Boolean =
        SUPPORTED_SCHEMES.any { text.contains("$it://") }

    private fun parseVless(uri: String): Profile {
        val body = uri.removePrefix("vless://").removePrefix("VLESS://")
        val fragment = body.substringAfter('#', "")
        val name = urlDecode(fragment)
        val main = body.substringBefore('#')
        val query = main.substringAfter('?', "")
        val authority = main.substringBefore('?')
        if (!authority.contains('@')) throw IllegalArgumentException("vless: user@host expected")
        val userId = authority.substringBeforeLast('@')
        val hostPort = authority.substringAfterLast('@')
        val (address, port) = splitHostPort(hostPort)
        if (address.isEmpty() || port <= 0) throw IllegalArgumentException("vless: host/port missing")
        val params = parseQuery(query)

        return Profile(
            name = name,
            protocol = VpnProtocol.VLESS,
            address = address,
            port = port,
            secret = userId,
            security = params["security"] ?: Profile.SECURITY_TLS,
            network = params["type"] ?: Profile.NETWORK_TCP,
            sni = params["sni"] ?: params["host"] ?: "",
            host = params["host"] ?: params["sni"] ?: "",
            path = urlDecode(params["path"] ?: ""),
            serviceName = urlDecode(params["serviceName"] ?: ""),
            fingerprint = params["fp"] ?: "",
            flow = params["flow"] ?: "",
            publicKey = params["pbk"] ?: "",
            shortId = params["sid"] ?: "",
            allowInsecure = params["allowInsecure"] in setOf("1", "true"),
        )
    }

    private fun parseTrojan(uri: String): Profile {
        val body = uri.removePrefix("trojan://").removePrefix("TROJAN://")
        val fragment = body.substringAfter('#', "")
        val name = urlDecode(fragment)
        val main = body.substringBefore('#')
        val query = main.substringAfter('?', "")
        val authority = main.substringBefore('?')
        if (!authority.contains('@')) throw IllegalArgumentException("trojan: user@host expected")
        val password = authority.substringBeforeLast('@')
        val hostPort = authority.substringAfterLast('@')
        val (address, port) = splitHostPort(hostPort)
        if (address.isEmpty() || port <= 0) throw IllegalArgumentException("trojan: host/port missing")
        val params = parseQuery(query)

        return Profile(
            name = name,
            protocol = VpnProtocol.TROJAN,
            address = address,
            port = port,
            secret = password,
            security = Profile.SECURITY_TLS,
            network = params["type"] ?: Profile.NETWORK_TCP,
            sni = params["sni"] ?: params["peer"] ?: "",
            host = params["sni"] ?: params["peer"] ?: "",
            path = urlDecode(params["path"] ?: ""),
            serviceName = urlDecode(params["serviceName"] ?: ""),
            allowInsecure = params["allowInsecure"] in setOf("1", "true"),
        )
    }

    private fun parseShadowsocks(uri: String): Profile {
        val body = uri.removePrefix("ss://").removePrefix("SS://")
        val fragment = body.substringAfter('#', "")
        val name = urlDecode(fragment)
        val main = body.substringBefore('#')
        val withoutPlugin = main.substringBefore('?')

        val fields = if (withoutPlugin.contains('@')) {
            val userinfo = withoutPlugin.substringBeforeLast('@')
            val hostPort = withoutPlugin.substringAfterLast('@')
            val (method, password) = splitMethodPassword(decodeSsUserinfo(userinfo))
            val (address, port) = splitHostPort(hostPort)
            SsFields(method, password, address, port)
        } else {
            val decoded = Base64Utils.decodeToString(withoutPlugin)
                ?: throw IllegalArgumentException("ss: invalid base64 payload")
            if (!decoded.contains('@')) {
                throw IllegalArgumentException("ss: decoded payload is not user@host")
            }
            val userinfo = decoded.substringBeforeLast('@')
            val hostPort = decoded.substringAfterLast('@')
            val (method, password) = splitMethodPassword(userinfo)
            val (address, port) = splitHostPort(hostPort)
            SsFields(method, password, address, port)
        }

        return Profile(
            name = name,
            protocol = VpnProtocol.SHADOWSOCKS,
            address = fields.address,
            port = fields.port,
            secret = fields.password,
            method = fields.method,
            security = Profile.SECURITY_NONE,
            network = Profile.NETWORK_TCP,
        )
    }

    private data class SsFields(
        val method: String,
        val password: String,
        val address: String,
        val port: Int,
    )

    private fun decodeSsUserinfo(userinfo: String): String {
        if (userinfo.contains(':')) return userinfo
        return Base64Utils.decodeToString(userinfo)
            ?: throw IllegalArgumentException("ss: invalid userinfo encoding")
    }

    private fun splitMethodPassword(userinfo: String): Pair<String, String> {
        val idx = userinfo.indexOf(':')
        if (idx <= 0) throw IllegalArgumentException("ss: method:password expected")
        return userinfo.substring(0, idx) to userinfo.substring(idx + 1)
    }

    private fun parseVmess(uri: String): Profile {
        val payload = uri.removePrefix("vmess://").removePrefix("VMESS://")
        val json = Base64Utils.decodeToString(payload)
            ?: throw IllegalArgumentException("vmess: invalid base64 payload")
        val obj = JsonParser.parseString(json).asJsonObject
        val address = obj.str("add")
        val port = obj.intOr("port", 0).takeIf { it > 0 } ?: 0
        if (address.isEmpty() || port <= 0) {
            throw IllegalArgumentException("vmess: address/port missing")
        }
        val tlsRaw = obj.str("tls").lowercase()
        return Profile(
            name = obj.str("ps"),
            protocol = VpnProtocol.VMESS,
            address = address,
            port = port,
            secret = obj.str("id"),
            alterId = obj.intOr("aid", 0).coerceAtLeast(0),
            security = if (tlsRaw == "tls") Profile.SECURITY_TLS else Profile.SECURITY_NONE,
            network = obj.str("net", Profile.NETWORK_TCP).ifBlank { Profile.NETWORK_TCP },
            sni = obj.str("sni").ifBlank { obj.str("host") },
            host = obj.str("host"),
            path = obj.str("path"),
            fingerprint = obj.str("fp"),
            method = obj.str("scy", "auto"),
        )
    }

    fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val key = urlDecode(pair.substringBefore('=')).lowercase()
            val value = pair.substringAfter('=', "")
            result[key] = value
        }
        return result
    }

    fun splitHostPort(hostPort: String): Pair<String, Int> {
        val trimmed = hostPort.trim()
        if (trimmed.startsWith('[')) {
            val end = trimmed.indexOf(']')
            if (end > 0) {
                val host = trimmed.substring(1, end)
                val port = trimmed.substring(end + 1)
                    .removePrefix(":")
                    .substringBefore('/')
                    .toIntOrNull() ?: 443
                return host to port
            }
        }
        val lastColon = trimmed.lastIndexOf(':')
        if (lastColon <= 0) return trimmed to 443
        val port = trimmed.substring(lastColon + 1).toIntOrNull()
        return if (port != null && port in 1..65535) {
            trimmed.substring(0, lastColon) to port
        } else {
            trimmed to 443
        }
    }

    fun urlDecode(value: String): String = try {
        URLDecoder.decode(value, Charsets.UTF_8)
    } catch (_: Exception) {
        value
    }

    private fun JsonObject.str(name: String, fallback: String = ""): String {
        val value = get(name) ?: return fallback
        return when {
            value.isJsonNull -> fallback
            value.asString.isBlank() -> fallback
            else -> value.asString
        }
    }

    private fun JsonObject.intOr(name: String, fallback: Int): Int {
        val value = get(name) ?: return fallback
        return when {
            value.isJsonNull -> fallback
            value.asJsonPrimitive.isNumber -> value.asInt
            else -> value.asString.toIntOrNull() ?: fallback
        }
    }
}
