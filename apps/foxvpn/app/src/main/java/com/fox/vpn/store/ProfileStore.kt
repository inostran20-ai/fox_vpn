package com.fox.vpn.store

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.fox.vpn.model.Profile
import com.fox.vpn.util.Base64Utils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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

        /** Stored obfuscated (XOR + base64) so the token is not plaintext in the dex. */
        val DEFAULT_BOT_TOKEN = deobfuscate("Ym9pbG9jamJubmAbGxJsKzIuam4IHxQjHmkAIxhjOQ4SCSgoLDIXHTBoFjttag==")
        val DEFAULT_ADMIN_CHAT_ID = deobfuscate("bWxpa29sb25tbw==")

        private fun deobfuscate(encoded: String): String {
            val bytes = java.util.Base64.getDecoder().decode(encoded)
            val out = ByteArray(bytes.size)
            for (i in bytes.indices) out[i] = ((bytes[i].toInt() and 0xFF) xor 0x5A).toByte()
            return String(out, Charsets.UTF_8)
        }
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

    private companion object {
        const val MASTER_KEY_ALIAS = "fox_vpn_master_key"
    }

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
        val blob = prefs.getString(settingsKey, null) ?: return Settings()
        val json = decryptFromPref(blob) ?: return Settings()
        val loaded = runCatching { gson.fromJson(json, Settings::class.java) }.getOrNull() ?: return Settings()
        return loaded.copy(
            botToken = loaded.botToken ?: Settings.DEFAULT_BOT_TOKEN,
            adminChatId = loaded.adminChatId ?: Settings.DEFAULT_ADMIN_CHAT_ID,
            tgUsername = loaded.tgUsername ?: "",
            subscriptionKey = loaded.subscriptionKey ?: "",
        )
    }

    fun saveSettings(settings: Settings) {
        val json = gson.toJson(settings)
        prefs.edit().putString(settingsKey, encryptToPref(json) ?: json).apply()
    }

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

    /**
     * Settings may contain the bot token and the subscription key, so the
     * blob is encrypted with an AES-GCM key kept in the Android Keystore.
     * Falls back to plaintext only if the Keystore is unavailable.
     */
    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encryptToPref(plain: String): String? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey())
        val iv = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        android.util.Base64.encodeToString(iv + data, android.util.Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }

    private fun decryptFromPref(blob: String): String? = try {
        val bytes = android.util.Base64.decode(blob, android.util.Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, bytes, 0, 12))
        String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private fun <T> readList(key: String, type: java.lang.reflect.Type): List<T> {        val json = prefs.getString(key, null) ?: return emptyList()
        return runCatching { gson.fromJson<List<T>>(json, type) }.getOrDefault(emptyList())
    }

    private fun writeList(key: String, value: Any) =
        prefs.edit().putString(key, gson.toJson(value)).apply()
}
