package com.fox.subs.model

import java.util.UUID

data class Plan(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val trafficGb: Int = 0,
    val durationDays: Int = 30,
    val price: Double = 0.0,
    val description: String = "",
) {
    val trafficUnlimited: Boolean get() = trafficGb <= 0
    val trafficMb: Long get() = trafficGb.toLong() * 1024L
}

data class Client(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val contact: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Raw share URI of a VPN server that subscriptions can include. */
data class ServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val uri: String,
    val addedAt: Long = System.currentTimeMillis(),
)

data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val clientId: String,
    val planId: String,
    val serverIds: List<String>,
    val token: String = UUID.randomUUID().toString().replace("-", ""),
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long,
    val trafficUsedMb: Long = 0L,
    val suspended: Boolean = false,
    val note: String = "",
)

enum class SubStatus {
    ACTIVE,
    EXPIRED,
    EXHAUSTED,
    SUSPENDED,
}

data class AdminSettings(
    val subscriptionBaseUrl: String = "",
    val businessName: String = "Fox Subs",
    val serverBaseUrl: String = "",
    val adminToken: String = "",
)

/** Registration request from the Fox VPN client (see server /api/register). */
data class Registration(
    val id: String = "",
    val tg_username: String = "",
    val device: String = "",
    val status: String = "pending",
    val created_at: Long = 0L,
    val key: String? = null,
)
