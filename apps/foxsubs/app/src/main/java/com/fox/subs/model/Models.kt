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
    val botToken: String = DEFAULT_BOT_TOKEN,
    val adminChatId: String = DEFAULT_ADMIN_CHAT_ID,
) {
    companion object {
        const val DEFAULT_BOT_TOKEN = "8536590844:AAH6qht04RENyD3ZyB9cTHSrrvhMGj2La70"
        const val DEFAULT_ADMIN_CHAT_ID = "7631565475"
    }
}

/** A user who wrote to the bot (usually after pressing /start). */
data class BotUser(
    val chatId: Long = 0L,
    val username: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val lastText: String = "",
    val lastSeenAt: Long = 0L,
) {
    val displayName: String
        get() = when {
            username.isNotBlank() -> "@$username"
            firstName.isNotBlank() -> firstName
            else -> chatId.toString()
        }
}
