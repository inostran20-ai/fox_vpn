package com.fox.vpn.parser

import com.fox.vpn.model.Profile
import com.fox.vpn.model.VpnProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareLinkParserTest {

    @Test
    fun parsesVlessSample() {
        val uri = "vless://cb794c97-bf05-4933-a8dd-d5caeda8396e@cfyes.777078.xyz:443" +
            "?encryption=none&type=ws&path=%2Fliangxin%2Fgb1&host=gb-lx.777096.xyz" +
            "&security=tls&sni=gb-lx.777096.xyz&fp=ios" +
            "#%F0%9F%87%AC%F0%9F%87%A7%E8%8B%B1%E5%9B%BD%E4%BC%A6%E6%95%A601%7CCTCU%7C0.1x"
        val profile = ShareLinkParser.parse(uri)
        assertNotNull(profile)
        assertEquals(VpnProtocol.VLESS, profile!!.protocol)
        assertEquals("cfyes.777078.xyz", profile.address)
        assertEquals(443, profile.port)
        assertEquals("cb794c97-bf05-4933-a8dd-d5caeda8396e", profile.secret)
        assertEquals("ws", profile.network)
        assertEquals(Profile.SECURITY_TLS, profile.security)
        assertEquals("gb-lx.777096.xyz", profile.sni)
        assertEquals("/liangxin/gb1", profile.path)
        assertEquals("ios", profile.fingerprint)
        assertTrue(profile.title.contains("0.1x"))
        assertEquals("🇬🇧", profile.flagEmoji)
    }

    @Test
    fun parsesShadowsocksSample() {
        val uri = "ss://MjAyMi1ibGFrZTMtY2hhY2hhMjAtcG9seTEzMDU6Q2cyRHc0T2hkQlpocWJlTzlaVEEzZy9Hay9BdnNyWVpHaEFKZUduUUl4ND0@13.40.96.255:443" +
            "#%F0%9F%87%A9%F0%9F%87%AA%20Germany%20%C2%B7%20Frankfurt%20%40configwireguard"
        val profile = ShareLinkParser.parse(uri)
        assertNotNull(profile)
        assertEquals(VpnProtocol.SHADOWSOCKS, profile!!.protocol)
        assertEquals("13.40.96.255", profile.address)
        assertEquals(443, profile.port)
        assertEquals("2022-blake3-chacha20-poly1305", profile.method)
        assertEquals(
            "Cg2Dw4OhdBZhqbeO9ZTA3g/Gk/AvsrYZGhAJeGnQIx4=",
            profile.secret,
        )
        assertEquals("🇩🇪", profile.flagEmoji)
    }

    @Test
    fun parsesVmessBase64() {
        val json = """{"v":"2","ps":"Test Server","add":"vm.example.com","port":"443","id":"d342d11e-d424-f89c-a746-2b68f1d75feb","aid":"0","scy":"auto","net":"ws","host":"cdn.example.com","path":"/ws","tls":"tls","sni":"vm.example.com","fp":"chrome"}"""
        val encoded = java.util.Base64.getEncoder().encodeToString(json.toByteArray())
        val profile = ShareLinkParser.parse("vmess://$encoded")
        assertNotNull(profile)
        assertEquals(VpnProtocol.VMESS, profile!!.protocol)
        assertEquals("vm.example.com", profile.address)
        assertEquals(443, profile.port)
        assertEquals("d342d11e-d424-f89c-a746-2b68f1d75feb", profile.secret)
        assertEquals(Profile.SECURITY_TLS, profile.security)
        assertEquals("/ws", profile.path)
        assertEquals("cdn.example.com", profile.host)
    }

    @Test
    fun parsesTrojan() {
        val profile = ShareLinkParser.parse("trojan://pass-word@tj.example.com:8443?sni=tj.example.com&type=tcp#Trojan%20DE")
        assertNotNull(profile)
        assertEquals(VpnProtocol.TROJAN, profile!!.protocol)
        assertEquals("pass-word", profile.secret)
        assertEquals(8443, profile.port)
        assertEquals("tj.example.com", profile.sni)
        assertEquals(Profile.SECURITY_TLS, profile.security)
    }

    @Test
    fun parsesMultipleFromText() {
        val text = "vless://id-1@a.com:443?security=tls&type=ws#One\n" +
            "ss://YWVzLTI1Ni1nY206cGFzcw@b.com:8388#Two\n" +
            "не ссылка\n"
        val profiles = ShareLinkParser.parseMultiple(text)
        assertEquals(2, profiles.size)
        assertEquals(VpnProtocol.VLESS, profiles[0].protocol)
        assertEquals(VpnProtocol.SHADOWSOCKS, profiles[1].protocol)
    }

    @Test
    fun parsesSemicolonSeparatedSubscription() {
        val payload = "vless://uuid-1@1.2.3.4:39200?security=tls&type=ws#S1; " +
            "vless://GgyYg_67hv6@5.6.7.8:443?security=tls&fp=chrome#S2"
        val profiles = ShareLinkParser.parseMultiple(payload)
        assertEquals(2, profiles.size)
        assertEquals("1.2.3.4", profiles[0].address)
        assertEquals("5.6.7.8", profiles[1].address)
        assertEquals("GgyYg_67hv6", profiles[1].secret)
    }

    @Test
    fun parsesBase64SubscriptionPayload() {
        val payload = "vless://id-1@a.com:443?security=tls&type=ws#One"
        val encoded = java.util.Base64.getEncoder()
            .encodeToString(payload.toByteArray(Charsets.UTF_8))
        val profiles = ShareLinkParser.parseMultiple(encoded)
        assertEquals(1, profiles.size)
        assertEquals("a.com", profiles[0].address)
    }

    @Test
    fun rejectsUnsupportedAndBroken() {
        assertEquals(null, ShareLinkParser.parse("https://example.com"))
        assertEquals(null, ShareLinkParser.parse("vless://broken"))
        assertEquals(null, ShareLinkParser.parse("ss://!!!not base64!!!"))
    }

    @Test
    fun splitsHostPortWithIpv6() {
        val (host, port) = ShareLinkParser.splitHostPort("[2001:db8::1]:8443")
        assertEquals("2001:db8::1", host)
        assertEquals(8443, port)
        val (host2, port2) = ShareLinkParser.splitHostPort("example.com")
        assertEquals("example.com", host2)
        assertEquals(443, port2)
    }

    @Test
    fun shareLinkRoundTripForVless() {
        val profile = Profile(
            name = "Test",
            protocol = VpnProtocol.VLESS,
            address = "example.com",
            port = 443,
            secret = "uuid-123",
            security = Profile.SECURITY_TLS,
            network = Profile.NETWORK_WS,
            sni = "cdn.example.com",
            host = "cdn.example.com",
            path = "/ray",
            fingerprint = "chrome",
        )
        val rebuilt = ShareLinkParser.parse(ShareLinkBuilder.build(profile))
        assertNotNull(rebuilt)
        assertEquals(profile.address, rebuilt!!.address)
        assertEquals(profile.port, rebuilt.port)
        assertEquals(profile.secret, rebuilt.secret)
        assertEquals(profile.path, rebuilt.path)
        assertEquals(profile.sni, rebuilt.sni)
        assertEquals(profile.fingerprint, rebuilt.fingerprint)
    }
}
