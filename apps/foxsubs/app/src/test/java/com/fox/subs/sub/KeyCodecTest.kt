package com.fox.subs.sub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyCodecTest {

    private val payload = listOf(
        "vless://11111111-2222-3333-4444-555555555555@example1.com:443?encryption=none&type=ws&path=%2Ftestpath%2Fgb1&host=example2.com&security=tls&sni=example2.com&fp=ios#GB-London-01",
        "ss://MjAyMi1ibGFrZTMtY2hhY2hhMjAtcG9seTEzMDU6RmFrZUtleUZvclRlc3RzT25seT09@203.0.113.11:443#DE-Frankfurt",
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
