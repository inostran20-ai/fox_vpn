package com.fox.subs.logic

import com.fox.subs.model.Plan
import com.fox.subs.model.ServerConfig
import com.fox.subs.model.SubStatus
import com.fox.subs.model.Subscription
import java.util.Base64

/**
 * Pure subscription business rules, free of Android dependencies so it can
 * be unit-tested on the JVM.
 */
object SubscriptionLogic {

    const val DAY_MS: Long = 24L * 60L * 60L * 1000L

    fun expiresAt(plan: Plan, from: Long = System.currentTimeMillis()): Long =
        from + plan.durationDays * DAY_MS

    fun status(subscription: Subscription, plan: Plan, now: Long = System.currentTimeMillis()): SubStatus = when {
        subscription.suspended -> SubStatus.SUSPENDED
        now >= subscription.expiresAt -> SubStatus.EXPIRED
        !plan.trafficUnlimited && subscription.trafficUsedMb >= plan.trafficMb -> SubStatus.EXHAUSTED
        else -> SubStatus.ACTIVE
    }

    fun remainingTrafficMb(subscription: Subscription, plan: Plan): Long? {
        if (plan.trafficUnlimited) return null
        return (plan.trafficMb - subscription.trafficUsedMb).coerceAtLeast(0)
    }

    fun remainingDays(subscription: Subscription, now: Long = System.currentTimeMillis()): Int =
        ((subscription.expiresAt - now + DAY_MS - 1) / DAY_MS).toInt().coerceAtLeast(0)

    /**
     * Builds the subscription payload the client app can import:
     * base64 of newline-separated share links, filtered to the servers
     * selected for this subscription.
     */
    fun buildPayload(subscription: Subscription, servers: List<ServerConfig>): String {
        val byId = servers.associateBy { it.id }
        val links = subscription.serverIds.mapNotNull { byId[it] }.map { it.uri }
        return encodePayload(links)
    }

    fun encodePayload(links: List<String>): String {
        val body = links.joinToString("\n") { it.trim() }
        return Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8))
    }

    fun subscriptionUrl(baseUrl: String, token: String): String {
        if (baseUrl.isBlank()) return ""
        val trimmed = baseUrl.trimEnd('/')
        return "$trimmed/$token"
    }

    fun formatPrice(price: Double): String {
        if (price <= 0.0) return "бесплатно"
        val rounded = (price * 100).toLong() / 100.0
        return if (rounded == rounded.toLong().toDouble()) {
            "${rounded.toLong()} ₽"
        } else {
            "$rounded ₽"
        }
    }

    fun formatTraffic(trafficGb: Int): String =
        if (trafficGb <= 0) "безлимит" else "$trafficGb ГБ"
}
