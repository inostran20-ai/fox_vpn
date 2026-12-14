package com.fox.subs.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareUriUtilsTest {

    @Test
    fun detectsSupportedSchemes() {
        assertTrue(ShareUriUtils.isSupported("vless://uuid@host:443#x"))
        assertTrue(ShareUriUtils.isSupported("ss://YWVz@host:8388#x"))
        assertTrue(ShareUriUtils.isSupported("vmess://eyJ2IjoiMiJ9"))
        assertTrue(ShareUriUtils.isSupported("trojan://pw@host:443#x"))
        assertFalse(ShareUriUtils.isSupported("https://example.com"))
        assertFalse(ShareUriUtils.isSupported("just text"))
    }

    @Test
    fun extractsUrisFromText() {
        val text = """
            мусор vless://uuid@a.example:443#London
            ss://YWVzQjI1Ni1nY206cGFzcw@b.example:8388#Berlin
            https://example.com
        """.trimIndent()
        val uris = ShareUriUtils.extractUris(text)
        assertEquals(2, uris.size)
        assertTrue(uris[0].startsWith("vless://"))
        assertTrue(uris[1].startsWith("ss://"))
    }

    @Test
    fun extractsUrisFromBase64Payload() {
        val payload = java.util.Base64.getEncoder()
            .encodeToString("vless://uuid@a.example:443#One".toByteArray())
        val uris = ShareUriUtils.extractUris(payload)
        assertEquals(1, uris.size)
        assertEquals("vless://uuid@a.example:443#One", uris[0])
    }

    @Test
    fun decodesDisplayName() {
        assertEquals(
            "🇩🇪 Germany · Frankfurt",
            ShareUriUtils.displayName(
                "ss://YWVz@13.40.96.255:443#%F0%9F%87%A9%F0%9F%87%AA%20Germany%20%C2%B7%20Frankfurt"
            ),
        )
        assertEquals("a.example:443", ShareUriUtils.displayName("vless://uuid@a.example:443?x=1"))
    }
}
