package com.fox.subs.logic

import com.fox.subs.model.Plan
import com.fox.subs.model.ServerConfig
import com.fox.subs.model.SubStatus
import com.fox.subs.model.Subscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionLogicTest {

    private val plan = Plan(
        id = "p1",
        name = "Месяц",
        trafficGb = 100,
        durationDays = 30,
        price = 199.0,
    )

    private val now = 1_700_000_000_000L

    @Test
    fun expiresAtAddsDuration() {
        assertEquals(now + 30 * SubscriptionLogic.DAY_MS, SubscriptionLogic.expiresAt(plan, now))
    }

    @Test
    fun activeSubscription() {
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf(),
            expiresAt = now + 10 * SubscriptionLogic.DAY_MS,
            trafficUsedMb = 1024,
        )
        assertEquals(SubStatus.ACTIVE, SubscriptionLogic.status(sub, plan, now))
        assertEquals(99L * 1024L, SubscriptionLogic.remainingTrafficMb(sub, plan))
    }

    @Test
    fun expiredWhenPastExpiry() {
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf(),
            expiresAt = now - 1,
        )
        assertEquals(SubStatus.EXPIRED, SubscriptionLogic.status(sub, plan, now))
    }

    @Test
    fun exhaustedWhenTrafficUsedUp() {
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf(),
            expiresAt = now + SubscriptionLogic.DAY_MS,
            trafficUsedMb = plan.trafficMb,
        )
        assertEquals(SubStatus.EXHAUSTED, SubscriptionLogic.status(sub, plan, now))
    }

    @Test
    fun suspendedWins() {
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf(),
            expiresAt = now - 1,
            suspended = true,
        )
        assertEquals(SubStatus.SUSPENDED, SubscriptionLogic.status(sub, plan, now))
    }

    @Test
    fun unlimitedPlanHasNoTrafficCap() {
        val unlimited = plan.copy(trafficGb = 0)
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf(),
            expiresAt = now + SubscriptionLogic.DAY_MS,
            trafficUsedMb = Long.MAX_VALUE / 2,
        )
        assertNull(SubscriptionLogic.remainingTrafficMb(sub, unlimited))
        assertEquals(SubStatus.ACTIVE, SubscriptionLogic.status(sub, unlimited, now))
    }

    @Test
    fun payloadIsBase64OfSelectedLinks() {
        val servers = listOf(
            ServerConfig(id = "s1", name = "A", uri = "vless://uuid@a.example:443?security=tls#A"),
            ServerConfig(id = "s2", name = "B", uri = "ss://YWVz@example.com:8388#B"),
        )
        val sub = Subscription(
            clientId = "c1",
            planId = "p1",
            serverIds = listOf("s2"),
            expiresAt = now,
        )
        val payload = SubscriptionLogic.buildPayload(sub, servers)
        val decoded = String(java.util.Base64.getDecoder().decode(payload), Charsets.UTF_8)
        assertEquals("ss://YWVz@example.com:8388#B", decoded)
        assertFalse(decoded.contains("vless"))
        assertTrue(payload.isNotBlank())
    }

    @Test
    fun subscriptionUrlJoinsBaseAndToken() {
        assertEquals(
            "https://panel.example.com/sub/token-1",
            SubscriptionLogic.subscriptionUrl("https://panel.example.com/sub/", "token-1"),
        )
        assertEquals("", SubscriptionLogic.subscriptionUrl("", "token-1"))
    }
}
