package com.fox.subs.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fox.subs.SubsApp
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.AdminSettings
import com.fox.subs.model.BotUser
import com.fox.subs.model.Client
import com.fox.subs.model.Plan
import com.fox.subs.model.ServerConfig
import com.fox.subs.model.SubStatus
import com.fox.subs.model.Subscription
import com.fox.subs.net.BotApi
import com.fox.subs.sub.KeyCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

class SubsViewModel : ViewModel() {

    private val store = SubsApp.instance.store

    private val _plans = MutableStateFlow(store.loadPlans())
    val plans: StateFlow<List<Plan>> = _plans.asStateFlow()

    private val _clients = MutableStateFlow(store.loadClients())
    val clients: StateFlow<List<Client>> = _clients.asStateFlow()

    private val _servers = MutableStateFlow(store.loadServers())
    val servers: StateFlow<List<ServerConfig>> = _servers.asStateFlow()

    private val _subscriptions = MutableStateFlow(store.loadSubscriptions())
    val subscriptions: StateFlow<List<Subscription>> = _subscriptions.asStateFlow()

    private val _settings = MutableStateFlow(store.loadSettings())
    val settings: StateFlow<AdminSettings> = _settings.asStateFlow()

    private val _botUsers = MutableStateFlow(store.loadBotUsers())
    val botUsers: StateFlow<List<BotUser>> = _botUsers.asStateFlow()

    private val _botStatus = MutableStateFlow("")
    val botStatus: StateFlow<String> = _botStatus.asStateFlow()

    private var lastUpdateId: Long = store.loadBotOffset()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    fun consumeSnackbar() {
        _snackbar.value = null
    }

    fun notify(message: String) {
        _snackbar.value = message
    }

    fun plan(id: String): Plan? = _plans.value.firstOrNull { it.id == id }
    fun client(id: String): Client? = _clients.value.firstOrNull { it.id == id }

    fun statusOf(subscription: Subscription): SubStatus = store.statusOf(subscription)
    fun payloadOf(subscription: Subscription): String = store.payloadOf(subscription)

    fun remainingTrafficMb(subscription: Subscription): Long? {
        val plan = plan(subscription.planId) ?: return null
        return SubscriptionLogic.remainingTrafficMb(subscription, plan)
    }

    fun savePlan(plan: Plan) {
        val plans = _plans.value.toMutableList()
        val index = plans.indexOfFirst { it.id == plan.id }
        if (index >= 0) plans[index] = plan else plans.add(plan)
        store.savePlans(plans)
        _plans.value = plans
    }

    fun deletePlan(planId: String) {
        if (_subscriptions.value.any { it.planId == planId }) {
            notify("Нельзя удалить план: есть подписки")
            return
        }
        store.savePlans(_plans.value.filterNot { it.id == planId })
        _plans.value = store.loadPlans()
    }

    fun saveClient(client: Client) {
        val clients = _clients.value.toMutableList()
        val index = clients.indexOfFirst { it.id == client.id }
        if (index >= 0) clients[index] = client else clients.add(client)
        store.saveClients(clients)
        _clients.value = clients
    }

    fun deleteClient(clientId: String) {
        if (_subscriptions.value.any { it.clientId == clientId }) {
            notify("Нельзя удалить клиента: есть подписки")
            return
        }
        store.saveClients(_clients.value.filterNot { it.id == clientId })
        _clients.value = store.loadClients()
    }

    fun importServers(text: String) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { store.importServerUris(text) }
            _servers.value = store.loadServers()
            notify(if (count > 0) "Добавлено серверов: $count" else "Ссылки не распознаны")
        }
    }

    fun deleteServer(serverId: String) {
        store.saveServers(_servers.value.filterNot { it.id == serverId })
        _servers.value = store.loadServers()
    }

    fun toggleServerIn(subscription: Subscription, serverId: String) {
        val ids = if (serverId in subscription.serverIds) {
            subscription.serverIds - serverId
        } else {
            subscription.serverIds + serverId
        }
        updateSubscription(subscription.copy(serverIds = ids))
    }

    fun createSubscription(clientId: String, planId: String, serverIds: List<String>, note: String) {
        val plan = plan(planId) ?: return
        val sub = Subscription(
            clientId = clientId,
            planId = planId,
            serverIds = serverIds,
            expiresAt = SubscriptionLogic.expiresAt(plan),
            note = note,
        )
        updateSubscription(sub)
        notify("Подписка выдана")
    }

    fun updateSubscription(subscription: Subscription) {
        val subs = _subscriptions.value.toMutableList()
        val index = subs.indexOfFirst { it.id == subscription.id }
        if (index >= 0) subs[index] = subscription else subs.add(0, subscription)
        store.saveSubscriptions(subs)
        _subscriptions.value = subs
    }

    fun deleteSubscription(subscriptionId: String) {
        store.saveSubscriptions(_subscriptions.value.filterNot { it.id == subscriptionId })
        _subscriptions.value = store.loadSubscriptions()
    }

    fun extendSubscription(subscription: Subscription, days: Int) {
        val base = maxOf(subscription.expiresAt, System.currentTimeMillis())
        updateSubscription(
            subscription.copy(
                expiresAt = base + days * SubscriptionLogic.DAY_MS,
                suspended = false,
            )
        )
    }

    fun addTraffic(subscription: Subscription, gigabytes: Int) {
        updateSubscription(
            subscription.copy(
                trafficUsedMb = (subscription.trafficUsedMb - gigabytes * 1024L).coerceAtLeast(0)
            )
        )
    }

    fun setSuspended(subscription: Subscription, suspended: Boolean) {
        updateSubscription(subscription.copy(suspended = suspended))
    }

    fun resetTraffic(subscription: Subscription) {
        updateSubscription(subscription.copy(trafficUsedMb = 0L))
    }

    fun saveSettings(transform: (AdminSettings) -> AdminSettings) {
        val updated = transform(_settings.value)
        store.saveSettings(updated)
        _settings.value = updated
    }

    fun exportJson(): String = store.exportAllJson()

    fun importJson(json: String): Boolean {
        val ok = store.importAllJson(json)
        if (ok) {
            _plans.value = store.loadPlans()
            _clients.value = store.loadClients()
            _servers.value = store.loadServers()
            _subscriptions.value = store.loadSubscriptions()
            _settings.value = store.loadSettings()
        }
        return ok
    }

    fun refreshBotStatus() {
        val token = _settings.value.botToken.trim()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { BotApi.getMe(token) }
            result.fold(
                onSuccess = { _botStatus.value = "Бот @${it.username} подключён" },
                onFailure = { _botStatus.value = "Бот не подключён: ${it.message}" },
            )
        }
    }

    /**
     * One long-polling cycle: blocks up to ~30 s waiting for bot messages.
     * Returns false when nothing was received (callers back off).
     */
    suspend fun pollBotUpdates(): Boolean {
        val token = _settings.value.botToken.trim()
        if (token.isBlank()) {
            _botStatus.value = "Укажите токен бота в настройках"
            return false
        }
        val result = withContext(Dispatchers.IO) {
            BotApi.getUpdates(token, lastUpdateId + 1, timeoutSec = 25)
        }
        return result.fold(
            onSuccess = { updates ->
                if (updates.isEmpty()) return true
                val users = _botUsers.value.associateBy { it.chatId }.toMutableMap()
                var maxId = lastUpdateId
                for (update in updates) {
                    if (update.update_id > maxId) maxId = update.update_id
                    val message = update.message ?: continue
                    val from = message.from ?: continue
                    if (from.is_bot) continue
                    val text = message.text ?: ""
                    users[from.id] = BotUser(
                        chatId = from.id,
                        username = from.username ?: "",
                        firstName = from.first_name ?: "",
                        lastName = from.last_name ?: "",
                        lastText = text,
                        lastSeenAt = message.date * 1000L,
                    )
                }
                lastUpdateId = maxId
                store.saveBotOffset(maxId)
                val sorted = users.values.sortedByDescending { it.lastSeenAt }
                store.saveBotUsers(sorted)
                _botUsers.value = sorted
                _botStatus.value = ""
                true
            },
            onFailure = {
                _botStatus.value = "Бот не подключён: ${it.message}"
                false
            },
        )
    }

    /**
     * Builds the self-contained subscription key locally — the whole payload
     * is packed inside the key, so no server is involved.
     */
    fun issueKey(
        planName: String,
        serverIds: List<String>,
        durationDays: Int,
        onIssued: (String) -> Unit,
    ) {
        val servers = _servers.value.filter { it.id in serverIds }
        if (servers.isEmpty()) {
            notify("Выберите хотя бы один сервер")
            return
        }
        val payload = servers.joinToString("; ") { it.uri }
        val expiresAt = System.currentTimeMillis() + durationDays * SubscriptionLogic.DAY_MS
        onIssued(KeyCodec.encode(payload, planName, expiresAt))
    }

    fun sendKeyToUser(user: BotUser, key: String, onSent: (Boolean) -> Unit) {
        val token = _settings.value.botToken.trim()
        val text = buildString {
            append("🔑 Ваш ключ подписки Fox VPN")
            append("\n\n")
            append(key)
            append("\n\nСкопируйте ключ и вставьте в Fox VPN → Подписки → «Подписка по ключу».")
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { BotApi.sendMessage(token, user.chatId, text) }
            result.fold(
                onSuccess = { notify("Ключ отправлен ${user.displayName}") },
                onFailure = { notify("Не удалось отправить: ${it.message}. Пользователь должен нажать Start у бота.") },
            )
            onSent(result.isSuccess)
        }
    }
}
