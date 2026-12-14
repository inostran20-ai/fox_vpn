package com.fox.vpn.core

import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import com.fox.vpn.store.Settings
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XrayConfigBuilderTest {

    private fun buildFor(profile: Profile): com.google.gson.JsonObject =
        JsonParser.parseString(XrayConfigBuilder.build(profile, Settings())).asJsonObject

    @Test
    fun buildsVlessWsTlsConfig() {
        val profile = Profile(
            name = "London",
            protocol = VpnProtocol.VLESS,
            address = "cf.example.com",
            port = 443,
            secret = "uuid-1",
            security = Profile.SECURITY_TLS,
            network = Profile.NETWORK_WS,
            sni = "sni.example.com",
            host = "host.example.com",
            path = "/ws",
            fingerprint = "ios",
        )
        val root = buildFor(profile)

        val inbounds = root.getAsJsonArray("inbounds")
        assertEquals(2, inbounds.size())
        assertEquals("tun", inbounds[0].asJsonObject.get("tag").asString)

        val proxy = root.getAsJsonArray("outbounds")[0].asJsonObject
        assertEquals("vless", proxy.get("protocol").asString)
        val vnext = proxy.getAsJsonObject("settings")
            .getAsJsonArray("vnext")[0].asJsonObject
        assertEquals("cf.example.com", vnext.get("address").asString)
        assertEquals(443, vnext.get("port").asInt)

        val stream = proxy.getAsJsonObject("streamSettings")
        assertEquals("ws", stream.get("network").asString)
        assertEquals("tls", stream.get("security").asString)
        val tls = stream.getAsJsonObject("tlsSettings")
        assertEquals("sni.example.com", tls.get("serverName").asString)
        assertEquals("ios", tls.get("fingerprint").asString)
        val ws = stream.getAsJsonObject("wsSettings")
        assertEquals("/ws", ws.get("path").asString)
        assertEquals("host.example.com", ws.getAsJsonObject("headers").get("Host").asString)
    }

    @Test
    fun buildsShadowsocksConfig() {
        val profile = Profile(
            name = "Frankfurt",
            protocol = VpnProtocol.SHADOWSOCKS,
            address = "13.40.96.255",
            port = 443,
            secret = "password-1",
            method = "2022-blake3-chacha20-poly1305",
        )
        val root = buildFor(profile)
        val proxy = root.getAsJsonArray("outbounds")[0].asJsonObject
        assertEquals("shadowsocks", proxy.get("protocol").asString)
        val server = proxy.getAsJsonObject("settings")
            .getAsJsonArray("servers")[0].asJsonObject
        assertEquals("2022-blake3-chacha20-poly1305", server.get("method").asString)
        assertEquals("password-1", server.get("password").asString)
        assertEquals(443, server.get("port").asInt)
    }

    @Test
    fun routesPrivateRangesDirectly() {
        val profile = Profile(
            name = "x",
            protocol = VpnProtocol.VLESS,
            address = "a.com",
            port = 443,
            secret = "id",
        )
        val root = buildFor(profile)
        val rules = root.getAsJsonArray("routing").asJsonObject.getAsJsonArray("rules")
        val direct = rules.first { it.asJsonObject.get("outboundTag")?.asString == "direct" }.asJsonObject
        val ips = direct.getAsJsonArray("ip").map { it.asString }
        assertTrue(ips.contains("192.168.0.0/16"))
        assertTrue(ips.contains("10.0.0.0/8"))
    }
}
