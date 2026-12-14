package com.fox.vpn.store

import android.content.Context
import android.content.SharedPreferences
import com.fox.vpn.model.Profile
import com.fox.vpn.util.Base64Utils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class Subscription(
    val id: String,
    val name: String,
    val url: String,
    val addedAt: Long,
    var lastUpdated: Long = 0L,
    var lastCount: Int = 0,
)

data class Settings(
    var themeMode: String = THEME_DARK,
    var allowInsecure: Boolean = false,
    var remoteDns: String = DEFAULT_DNS,
    var muxEnabled: Boolean = false,
    var autoUpdateSubscriptions: Boolean = true,
    var botToken: String = DEFAULT_BOT_TOKEN,
    var adminChatId: String = DEFAULT_ADMIN_CHAT_ID,
    var tgUsername: String = "",
    var subscriptionKey: String = "",
) {
    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        const val DEFAULT_DNS = "1.1.1.1"
        const val DEFAULT_BOT_TOKEN = "8536590844:AAH6qht04RENyD3ZyB9cTHSrrvhMGj2La70"
        const val DEFAULT_ADMIN_CHAT_ID = "7631565475"
    }
}

/**
 * JSON-file backed persistence in app-private storage.
 * Gson keeps the schema flexible without a database dependency.
 */
class ProfileStore(context: Context) {

    private val gson = Gson()
    private val prefs: SharedPreferences =
        context.getSharedPreferences("fox_vpn_store", Context.MODE_PRIVATE)

    private val profilesKey = "profiles"
    private val subsKey = "subscriptions"
    private val settingsKey = "settings"
    private val activeKey = "active_profile_id"

    fun loadProfiles(): List<Profile> = readList(profilesKey, object : TypeToken<List<Profile>>() {}.type)

    fun saveProfiles(profiles: List<Profile>) = writeList(profilesKey, profiles)

    fun upsertProfile(profile: Profile) {
        val profiles = loadProfiles().toMutableList()
        val index = profiles.indexOfFirst { it.id == profile.id }
        if (index >= 0) profiles[index] = profile else profiles.add(0, profile)
        saveProfiles(profiles)
    }

    fun deleteProfile(id: String) {
        saveProfiles(loadProfiles().filterNot { it.id == id })
        if (getActiveProfileId() == id) setActiveProfileId(null)
    }

    fun loadSubscriptions(): List<Subscription> =
        readList(subsKey, object : TypeToken<List<Subscription>>() {}.type)

    fun saveSubscriptions(subs: List<Subscription>) = writeList(subsKey, subs)

    fun loadSettings(): Settings {
        val json = prefs.getString(settingsKey, null) ?: return Settings()
        val loaded = runCatching { gson.fromJson(json, Settings::class.java) }.getOrNull() ?: return Settings()
        return loaded.copy(
            botToken = loaded.botToken ?: Settings.DEFAULT_BOT_TOKEN,
            adminChatId = loaded.adminChatId ?: Settings.DEFAULT_ADMIN_CHAT_ID,
            tgUsername = loaded.tgUsername ?: "",
            subscriptionKey = loaded.subscriptionKey ?: "",
        )
    }

    fun saveSettings(settings: Settings) =
        prefs.edit().putString(settingsKey, gson.toJson(settings)).apply()

    fun getActiveProfileId(): String? = prefs.getString(activeKey, null)

    fun setActiveProfileId(id: String?) =
        prefs.edit().putString(activeKey, id).apply()

    fun importProfilesJson(json: String): Int {
        val imported = runCatching<List<Profile>> {
            gson.fromJson(json, object : TypeToken<List<Profile>>() {}.type)
        }.getOrNull() ?: return 0
        val existing = loadProfiles().toMutableList()
        var count = 0
        for (p in imported) {
            if (existing.none { it.address == p.address && it.port == p.port && it.secret == p.secret }) {
                existing.add(p.copy(id = java.util.UUID.randomUUID().toString()))
                count++
            }
        }
        saveProfiles(existing)
        return count
    }

    fun exportProfilesJson(): String = gson.toJson(loadProfiles())

    fun exportSubscriptionsBase64(): String =
        Base64Utils.encode(exportProfilesJson().toByteArray(Charsets.UTF_8))

    private fun <T> readList(key: String, type: java.lang.reflect.Type): List<T> {
        val json = prefs.getString(key, null) ?: return emptyList()
        return runCatching { gson.fromJson<List<T>>(json, type) }.getOrDefault(emptyList())
    }

    private fun writeList(key: String, value: Any) =
        prefs.edit().putString(key, gson.toJson(value)).apply()
}
