package com.fox.vpn.model

import java.util.UUID

enum class VpnProtocol(val scheme: String) {
    VLESS("vless"),
    VMESS("vmess"),
    SHADOWSOCKS("ss"),
    TROJAN("trojan");

    companion object {
        fun fromScheme(scheme: String): VpnProtocol? =
            entries.firstOrNull { it.scheme == scheme.lowercase() }
    }
}

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: VpnProtocol,
    val address: String,
    val port: Int,
    val secret: String,
    val security: String = SECURITY_NONE,
    val network: String = NETWORK_TCP,
    val sni: String = "",
    val host: String = "",
    val path: String = "",
    val serviceName: String = "",
    val fingerprint: String = "",
    val flow: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val allowInsecure: Boolean = false,
    val alterId: Int = 0,
    val method: String = "",
    val source: String = SOURCE_MANUAL,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val title: String get() = name.ifBlank { "$address:$port" }

    val flagEmoji: String
        get() = FlagEmoji.fromName(title)

    companion object {
        const val SECURITY_NONE = "none"
        const val SECURITY_TLS = "tls"
        const val SECURITY_REALITY = "reality"
        const val NETWORK_TCP = "tcp"
        const val NETWORK_WS = "ws"
        const val NETWORK_GRPC = "grpc"
        const val NETWORK_HTTP = "http"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_SUBSCRIPTION = "subscription"
        const val SOURCE_SHARE = "share"
    }
}

object FlagEmoji {
    private val COUNTRIES = listOf(
        "🇬🇧" to listOf("gb", "uk", "англия", "британ", "лондон", "united kingdom", "britain", "london"),
        "🇩🇪" to listOf("de", "герман", "франкфурт", "germany", "frankfurt", "berlin"),
        "🇺🇸" to listOf("us", "usa", "сша", "америк", "united states", "america", "dallas", "new york"),
        "🇳🇱" to listOf("nl", "нидерланд", "голланд", "netherlands", "amsterdam"),
        "🇫🇷" to listOf("fr", "франц", "france", "paris"),
        "🇯🇵" to listOf("jp", "япон", "japan", "tokyo"),
        "🇭🇰" to listOf("hk", "гонконг", "hong kong"),
        "🇸🇬" to listOf("sg", "сингапур", "singapore"),
        "🇹🇷" to listOf("tr", "турц", "turkey", "istanbul"),
        "🇷🇺" to listOf("ru", "росси", "russia", "moscow"),
        "🇫🇮" to listOf("fi", "финлянд", "finland", "helsinki"),
        "🇵🇱" to listOf("pl", "польш", "poland", "warsaw"),
        "🇰🇿" to listOf("kz", "казахстан", "kazakhstan"),
        "🇦🇪" to listOf("ae", "эмират", "dubai", "united arab"),
        "🇨🇦" to listOf("ca", "канад", "canada", "toronto"),
        "🇦🇺" to listOf("au", "австрали", "australia", "sydney"),
    )

    fun fromName(name: String): String {
        fromFlagEmoji(name)?.let { return it }
        val lower = name.lowercase()
        for ((flag, keywords) in COUNTRIES) {
            if (keywords.any { lower.contains(it) }) return flag
        }
        return "🦊"
    }

    /** Uses a leading regional-indicator pair (a real flag emoji) as-is. */
    private fun fromFlagEmoji(name: String): String? {
        if (name.length < 4) return null
        val isFlag = name[0] == '\uD83C' && name[1] in '\uDDE6'..'\uDDFF' &&
            name[2] == '\uD83C' && name[3] in '\uDDE6'..'\uDDFF'
        return if (isFlag) name.take(4) else null
    }
}
