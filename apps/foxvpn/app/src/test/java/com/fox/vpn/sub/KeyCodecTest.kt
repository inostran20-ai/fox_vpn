package com.fox.vpn.sub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyCodecTest {

    private val payload = listOf(
        "vless://11111111-2222-3333-4444-555555555555@example1.com:443?encryption=none&type=ws&path=%2Ftestpath%2Fgb1&host=example2.com&security=tls&sni=example2.com&fp=ios#GB-London-01",
        "vless://FakeUser_FakePass_9x8y7z@203.0.113.10:39200?type=tcp#DE-Frankfurt-02",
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
    fun `key stays under 1500 chars for a five-server payload`() {
        val big = List(5) { "vless://uuid-$it@server$it.example.com:443?security=tls&fp=chrome#Server-0$it" }
            .joinToString("; ")
        val key = KeyCodec.encode(big, "Plan", 0L)
        assertTrue("key length ${key.length}", key.length < 1500)
    }

    @Test
    fun `decode tolerates whitespace and newlines inside key`() {
        val key = KeyCodec.encode(payload, "n", 5L)
        val broken = key.chunked(40).joinToString("\n")
        assertEquals(payload, KeyCodec.decode(broken).getOrThrow().payload)
    }

    @Test
    fun `decode rejects garbage`() {
        assertTrue(KeyCodec.decode("HELLO-WORLD-123").isFailure)
        assertTrue(KeyCodec.decode("").isFailure)
    }

    @Test
    fun `decode accepts missing expiry`() {
        val key = KeyCodec.encode(payload, "", 0L)
        val decoded = KeyCodec.decode(key).getOrThrow()
        assertEquals(0L, decoded.expiresAt)
        assertEquals(payload, decoded.payload)
    }
}
