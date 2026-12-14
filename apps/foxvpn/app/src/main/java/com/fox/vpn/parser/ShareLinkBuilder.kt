package com.fox.vpn.parser

import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import com.fox.vpn.util.Base64Utils
import java.net.URLEncoder
import com.google.gson.JsonObject

/**
 * Builds share links (vless://, ss://, vmess://, trojan://) from [Profile].
 */
object ShareLinkBuilder {

    fun build(profile: Profile): String = when (profile.protocol) {
        VpnProtocol.VLESS -> buildVless(profile)
        VpnProtocol.TROJAN -> buildTrojan(profile)
        VpnProtocol.SHADOWSOCKS -> buildShadowsocks(profile)
        VpnProtocol.VMESS -> buildVmess(profile)
    }

    fun buildBase64List(profiles: List<Profile>): String =
        Base64Utils.encodeString(profiles.joinToString("\n") { build(it) })

    private fun buildVless(p: Profile): String {
        val params = mutableListOf<String>()
        params.add("encryption=none")
        params.add("type=${p.network}")
        when (p.security) {
            Profile.SECURITY_TLS, Profile.SECURITY_REALITY -> {
                params.add("security=${p.security}")
                if (p.sni.isNotBlank()) params.add("sni=${encode(p.sni)}")
                if (p.fingerprint.isNotBlank()) params.add("fp=${p.fingerprint}")
                if (p.allowInsecure) params.add("allowInsecure=1")
                if (p.security == Profile.SECURITY_REALITY) {
                    if (p.publicKey.isNotBlank()) params.add("pbk=${encode(p.publicKey)}")
                    if (p.shortId.isNotBlank()) params.add("sid=${p.shortId}")
                }
            }
            else -> params.add("security=none")
        }
        when (p.network) {
            Profile.NETWORK_WS -> {
                if (p.path.isNotBlank()) params.add("path=${encode(p.path)}")
                if (p.host.isNotBlank()) params.add("host=${encode(p.host)}")
            }
            Profile.NETWORK_GRPC -> {
                if (p.serviceName.isNotBlank()) params.add("serviceName=${encode(p.serviceName)}")
            }
            Profile.NETWORK_HTTP -> {
                if (p.host.isNotBlank()) params.add("host=${encode(p.host)}")
                if (p.path.isNotBlank()) params.add("path=${encode(p.path)}")
            }
        }
        if (p.flow.isNotBlank()) params.add("flow=${p.flow}")
        val query = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        return "vless://${p.secret}@${hostPort(p)}$query#${encode(p.title)}"
    }

    private fun buildTrojan(p: Profile): String {
        val params = mutableListOf<String>()
        if (p.sni.isNotBlank()) params.add("sni=${encode(p.sni)}")
        if (p.allowInsecure) params.add("allowInsecure=1")
        params.add("type=${p.network}")
        if (p.network == Profile.NETWORK_WS) {
            if (p.path.isNotBlank()) params.add("path=${encode(p.path)}")
            if (p.host.isNotBlank()) params.add("host=${encode(p.host)}")
        }
        val query = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        return "trojan://${encode(p.secret)}@${hostPort(p)}$query#${encode(p.title)}"
    }

    private fun buildShadowsocks(p: Profile): String {
        val userinfo = Base64Utils.encodeUrlSafe("${p.method}:${p.secret}".toByteArray(Charsets.UTF_8))
        return "ss://$userinfo@${hostPort(p)}#${encode(p.title)}"
    }

    private fun buildVmess(p: Profile): String {
        val obj = JsonObject()
        obj.addProperty("v", "2")
        obj.addProperty("ps", p.title)
        obj.addProperty("add", p.address)
        obj.addProperty("port", p.port.toString())
        obj.addProperty("id", p.secret)
        obj.addProperty("aid", p.alterId.toString())
        obj.addProperty("scy", p.method.ifBlank { "auto" })
        obj.addProperty("net", p.network)
        obj.addProperty("host", p.host)
        obj.addProperty("path", p.path)
        obj.addProperty("tls", if (p.security == Profile.SECURITY_TLS) "tls" else "")
        obj.addProperty("sni", p.sni)
        obj.addProperty("fp", p.fingerprint)
        return "vmess://${Base64Utils.encodeString(obj.toString())}"
    }

    private fun hostPort(p: Profile): String =
        if (p.address.contains(':')) "[${p.address}]:${p.port}" else "${p.address}:${p.port}"

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8)
}
