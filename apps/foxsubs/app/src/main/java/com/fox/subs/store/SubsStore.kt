package com.fox.subs.store

import android.content.Context
import android.content.SharedPreferences
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.AdminSettings
import com.fox.subs.model.BotUser
import com.fox.subs.model.Client
import com.fox.subs.model.Plan
import com.fox.subs.model.ServerConfig
import com.fox.subs.model.SubStatus
import com.fox.subs.model.Subscription
import com.fox.subs.parser.ShareUriUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Gson/SharedPreferences persistence. Volumes here are small (tens of
 * plans, hundreds of subscriptions), so JSON files are enough and keep
 * the dependency footprint minimal.
 */
class SubsStore(context: Context) {

    private val gson = Gson()
    private val prefs: SharedPreferences =
        context.getSharedPreferences("fox_subs_store", Context.MODE_PRIVATE)

    private val plansKey = "plans"
    private val clientsKey = "clients"
    private val serversKey = "servers"
    private val subsKey = "subscriptions"
    private val settingsKey = "admin_settings"
    private val botUsersKey = "bot_users"
    private val botOffsetKey = "bot_update_offset"

    fun loadPlans(): List<Plan> = readList(plansKey, object : TypeToken<List<Plan>>() {}.type)
    fun savePlans(v: List<Plan>) = writeList(plansKey, v)

    fun loadClients(): List<Client> = readList(clientsKey, object : TypeToken<List<Client>>() {}.type)
    fun saveClients(v: List<Client>) = writeList(clientsKey, v)

    fun loadServers(): List<ServerConfig> = readList(serversKey, object : TypeToken<List<ServerConfig>>() {}.type)
    fun saveServers(v: List<ServerConfig>) = writeList(serversKey, v)

    fun loadSubscriptions(): List<Subscription> =
        readList(subsKey, object : TypeToken<List<Subscription>>() {}.type)

    fun saveSubscriptions(v: List<Subscription>) = writeList(subsKey, v)

    fun loadSettings(): AdminSettings {
        val json = prefs.getString(settingsKey, null) ?: return AdminSettings()
        val loaded = runCatching { gson.fromJson(json, AdminSettings::class.java) }.getOrNull() ?: return AdminSettings()
        return loaded.copy(
            botToken = loaded.botToken ?: AdminSettings.DEFAULT_BOT_TOKEN,
            adminChatId = loaded.adminChatId ?: AdminSettings.DEFAULT_ADMIN_CHAT_ID,
            businessName = loaded.businessName ?: "Fox Subs",
            subscriptionBaseUrl = loaded.subscriptionBaseUrl ?: "",
        )
    }

    fun saveSettings(v: AdminSettings) =
        prefs.edit().putString(settingsKey, gson.toJson(v)).apply()

    fun loadBotUsers(): List<BotUser> =
        readList(botUsersKey, object : TypeToken<List<BotUser>>() {}.type)

    fun saveBotUsers(v: List<BotUser>) = writeList(botUsersKey, v)

    fun loadBotOffset(): Long = prefs.getLong(botOffsetKey, -1L)

    fun saveBotOffset(v: Long) = prefs.edit().putLong(botOffsetKey, v).apply()

    fun plan(id: String): Plan? = loadPlans().firstOrNull { it.id == id }
    fun client(id: String): Client? = loadClients().firstOrNull { it.id == id }

    fun statusOf(subscription: Subscription, now: Long = System.currentTimeMillis()): SubStatus {
        val plan = plan(subscription.planId) ?: return SubStatus.EXPIRED
        return SubscriptionLogic.status(subscription, plan, now)
    }

    fun payloadOf(subscription: Subscription): String =
        SubscriptionLogic.buildPayload(subscription, loadServers())

    fun exportAllJson(): String {
        val root = linkedMapOf(
            "plans" to loadPlans(),
            "clients" to loadClients(),
            "servers" to loadServers(),
            "subscriptions" to loadSubscriptions(),
            "settings" to loadSettings(),
        )
        return gson.toJson(root)
    }

    fun importAllJson(json: String): Boolean {
        val parsed = runCatching { gson.fromJson(json, Backup::class.java) }.getOrNull()
            ?: return false
        if (parsed.plans != null) savePlans(parsed.plans)
        if (parsed.clients != null) saveClients(parsed.clients)
        if (parsed.servers != null) saveServers(parsed.servers)
        if (parsed.subscriptions != null) saveSubscriptions(parsed.subscriptions)
        if (parsed.settings != null) saveSettings(parsed.settings)
        return true
    }

    /** Imports pasted share links (vless://, ss://, …), one per line. Returns count. */
    fun importServerUris(text: String): Int {
        val uris = ShareUriUtils.extractUris(text)
        if (uris.isEmpty()) return 0
        val servers = loadServers().toMutableList()
        var added = 0
        for (uri in uris) {
            val duplicate = servers.any { it.uri == uri }
            if (!duplicate) {
                servers.add(
                    ServerConfig(
                        name = ShareUriUtils.displayName(uri),
                        uri = uri,
                    )
                )
                added++
            }
        }
        saveServers(servers)
        return added
    }

    data class Backup(
        val plans: List<Plan>?,
        val clients: List<Client>?,
        val servers: List<ServerConfig>?,
        val subscriptions: List<Subscription>?,
        val settings: AdminSettings?,
    )

    private fun <T> readList(key: String, type: java.lang.reflect.Type): List<T> {
        val json = prefs.getString(key, null) ?: return emptyList()
        return runCatching { gson.fromJson<List<T>>(json, type) }.getOrDefault(emptyList())
    }

    private fun writeList(key: String, value: Any) =
        prefs.edit().putString(key, gson.toJson(value)).apply()
}
