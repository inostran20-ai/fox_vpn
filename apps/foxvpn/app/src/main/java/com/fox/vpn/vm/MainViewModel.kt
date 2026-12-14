package com.fox.vpn.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fox.vpn.FoxApp
import com.fox.vpn.core.FoxVpnService
import com.fox.vpn.core.VpnState
import com.fox.vpn.model.Profile
import com.fox.vpn.net.SubscriptionFetcher
import com.fox.vpn.parser.ShareLinkParser
import com.fox.vpn.store.Settings
import com.fox.vpn.store.Subscription
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel : ViewModel() {

    private val store = FoxApp.instance.store

    private val _settings = MutableStateFlow(store.loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _profiles = MutableStateFlow(store.loadProfiles())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _subscriptions = MutableStateFlow(store.loadSubscriptions())
    val subscriptions: StateFlow<List<Subscription>> = _subscriptions.asStateFlow()

    private val _activeId = MutableStateFlow(store.getActiveProfileId())
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    val vpnState: StateFlow<VpnState> = FoxVpnService.stateFlow
    val stats = FoxVpnService.statsFlow

    private var pendingProfile: Profile? = null

    fun consumeSnackbar() {
        _snackbar.value = null
    }

    fun notify(message: String) {
        _snackbar.value = message
    }

    fun startVpn(profile: Profile) {
        FoxVpnService.resetStats()
        FoxVpnService.start(FoxApp.instance, profile)
    }

    fun stopVpn() {
        FoxVpnService.stop(FoxApp.instance)
    }

    fun toggleVpn(profile: Profile?) {
        when (vpnState.value) {
            is VpnState.Running, is VpnState.Starting -> stopVpn()
            else -> profile?.let { startVpn(it) }
        }
    }

    fun onVpnPermissionResult(granted: Boolean) {
        val profile = pendingProfile
        pendingProfile = null
        if (granted && profile != null) startVpn(profile)
        else if (!granted) notify("Разрешение VPN не выдано")
    }

    fun setPendingProfile(profile: Profile?) {
        pendingProfile = profile
    }

    fun selectProfile(profile: Profile) {
        store.setActiveProfileId(profile.id)
        _activeId.value = profile.id
    }

    fun deleteProfile(profile: Profile) {
        store.deleteProfile(profile.id)
        _profiles.value = store.loadProfiles()
        notify("Удалено: ${profile.title}")
    }

    fun addFromText(text: String, source: String = Profile.SOURCE_SHARE) {
        val parsed = ShareLinkParser.parseMultiple(text)
        if (parsed.isEmpty()) {
            notify("Не найдено ни одной конфигурации")
            return
        }
        var added = 0
        for (profile in parsed) {
            val duplicate = _profiles.value.any {
                it.address == profile.address && it.port == profile.port && it.secret == profile.secret
            }
            if (!duplicate) {
                store.upsertProfile(profile.copy(source = source))
                added++
            }
        }
        _profiles.value = store.loadProfiles()
        notify(if (added > 0) "Добавлено серверов: $added" else "Все серверы уже есть в списке")
    }

    fun saveProfile(profile: Profile) {
        store.upsertProfile(profile)
        _profiles.value = store.loadProfiles()
        notify("Сохранено")
    }

    fun getProfile(id: String): Profile? = _profiles.value.firstOrNull { it.id == id }

    fun updateSettings(transform: (Settings) -> Settings) {
        val updated = transform(_settings.value)
        store.saveSettings(updated)
        _settings.value = updated
    }

    fun addSubscription(name: String, url: String) {
        val subs = _subscriptions.value.toMutableList()
        subs.add(
            Subscription(
                id = java.util.UUID.randomUUID().toString(),
                name = name.ifBlank { url },
                url = url,
                addedAt = System.currentTimeMillis(),
            )
        )
        store.saveSubscriptions(subs)
        _subscriptions.value = subs
        refreshSubscription(subs.last())
    }

    fun deleteSubscription(subscription: Subscription) {
        val subs = _subscriptions.value.filterNot { it.id == subscription.id }
        store.saveSubscriptions(subs)
        _subscriptions.value = subs
    }

    fun refreshSubscription(subscription: Subscription) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SubscriptionFetcher.fetch(subscription.url)
            }
            val subs = _subscriptions.value.toMutableList()
            val index = subs.indexOfFirst { it.id == subscription.id }
            if (index >= 0) {
                subs[index] = subscription.copy(
                    lastUpdated = System.currentTimeMillis(),
                    lastCount = result.profiles.size,
                )
                store.saveSubscriptions(subs)
                _subscriptions.value = subs
            }
            if (result.error != null) {
                notify("Ошибка обновления: ${result.error}")
            } else if (result.profiles.isEmpty()) {
                notify("Подписка пуста или не распознана")
            } else {
                addFromText(
                    result.profiles.joinToString("\n") { linkOf(it) },
                    source = subscription.url,
                )
            }
        }
    }

    private fun linkOf(profile: Profile): String =
        com.fox.vpn.parser.ShareLinkBuilder.build(profile)

    suspend fun measureTcpPing(profile: Profile): Int = withContext(Dispatchers.IO) {
        try {
            val start = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(profile.address, profile.port), 4000)
            }
            (System.currentTimeMillis() - start).toInt()
        } catch (_: Exception) {
            -1
        }
    }

    fun autoUpdateSubscriptionsIfNeeded() {
        if (!_settings.value.autoUpdateSubscriptions) return
        val staleBefore = System.currentTimeMillis() - 60L * 60L * 1000L
        for (sub in _subscriptions.value) {
            if (sub.lastUpdated < staleBefore) refreshSubscription(sub)
        }
    }

    fun registerOnServer(rawUsername: String) {
        val settings = _settings.value
        val server = com.fox.vpn.net.FoxApi.normalizeServer(settings.serverBaseUrl)
        if (server.isBlank()) {
            notify("Укажите адрес сервера в настройках")
            return
        }
        val username = rawUsername.trim().lstrip("@")
        if (!Regex("^[A-Za-z0-9_]{4,32}$").matches(username)) {
            notify("Ник в Telegram: 4-32 символа, латиница/цифры/_")
            return
        }
        viewModelScope.launch {
            val device = android.os.Build.MODEL ?: "android"
            val result = withContext(Dispatchers.IO) {
                com.fox.vpn.net.FoxApi.register(server, username, device)
            }
            result.fold(
                onSuccess = {
                    updateSettings { s -> s.copy(tgUsername = username) }
                    notify("Заявка отправлена: @$username. Ключ пришлёт администратор в Telegram.")
                },
                onFailure = { notify("Не удалось отправить заявку: ${it.message}") },
            )
        }
    }

    fun loadSubscriptionByKey(rawKey: String) {
        val settings = _settings.value
        val server = com.fox.vpn.net.FoxApi.normalizeServer(settings.serverBaseUrl)
        val key = rawKey.trim().uppercase()
        if (server.isBlank()) {
            notify("Укажите адрес сервера в настройках")
            return
        }
        if (key.isBlank()) {
            notify("Введите ключ")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                com.fox.vpn.net.FoxApi.fetchSubscriptionByKey(server, key)
            }
            result.fold(
                onSuccess = { payload ->
                    addFromText(payload, source = "$server/sub/$key")
                    updateSettings { s -> s.copy(subscriptionKey = key) }
                    val exists = _subscriptions.value.any { it.url == "$server/sub/$key" }
                    if (!exists) {
                        val subs = _subscriptions.value.toMutableList()
                        subs.add(
                            Subscription(
                                id = java.util.UUID.randomUUID().toString(),
                                name = "Ключ $key",
                                url = "$server/sub/$key",
                                addedAt = System.currentTimeMillis(),
                            )
                        )
                        store.saveSubscriptions(subs)
                        _subscriptions.value = subs
                    }
                    notify("Подписка по ключу $key загружена")
                },
                onFailure = { notify("Ключ не найден или сервер недоступен: ${it.message}") },
            )
        }
    }
}

private fun String.lstrip(prefix: String): String =
    if (startsWith(prefix)) drop(prefix.length) else this
