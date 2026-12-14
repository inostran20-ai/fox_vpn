package com.fox.subs.sub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyCodecTest {

    private val payload = listOf(
        "vless://cb794c97-bf05-4933-a8dd-d5caeda8396e@cfyes.777078.xyz:443?encryption=none&type=ws&path=%2Fliangxin%2Fgb1&host=gb-lx.777096.xyz&security=tls&sni=gb-lx.777096.xyz&fp=ios#GB-London-01",
        "ss://MjAyMi1ibGFrZTMtY2hhY2hhMjAtcG9seTEzMDU6Q2cyRHc0T2hkQlpocWJlTzlaVEEzZy9Hay9BdnNyWVpHaEFKZUduUUl4ND0@13.40.96.255:443#DE-Frankfurt",
    ).joinToString("; ")

    @Test
    fun `round trip keeps payload, name and expiry`() {
        val key = KeyCodec.encode(payload, "Тариф Стандарт", 1735689600000L)
        assertTrue(key.startsWith("FOX1-"))

        val decoded = KeyCodec.decode(key).getOrThrow()
        assertEquals(payload, decoded.payload)
        assertEquals("Тариф Стандарт", decoded.name)
        assertEquals(1735689600000L, decoded.expiresAt)
    }

    @Test
    fun `decode tolerates whitespace and newlines inside key`() {
        val key = KeyCodec.encode(payload, "n", 5L)
        val broken = key.chunked(40).joinToString("\n")
        assertEquals(payload, KeyCodec.decode(broken).getOrThrow().payload)
    }

    @Test
    fun `decode rejects garbage`() {
        assertTrue(KeyCodec.decode("NOT-A-KEY").isFailure)
        assertTrue(KeyCodec.decode("").isFailure)
    }

    @Test
    fun `five-server payload stays under 1500 chars`() {
        val big = List(5) { "vless://uuid-$it@server$it.example.com:443?security=tls&fp=chrome#Server-0$it" }
            .joinToString("; ")
        val key = KeyCodec.encode(big, "Plan", 0L)
        assertTrue("key length ${key.length}", key.length < 1500)
    }
}
