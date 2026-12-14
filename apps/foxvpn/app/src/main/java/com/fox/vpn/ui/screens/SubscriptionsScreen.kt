package com.fox.vpn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fox.vpn.store.Subscription
import com.fox.vpn.ui.Format
import com.fox.vpn.ui.theme.HappMint
import com.fox.vpn.ui.theme.HappTextDim
import com.fox.vpn.ui.theme.HappViolet
import com.fox.vpn.vm.MainViewModel

@Composable
fun SubscriptionsScreen(viewModel: MainViewModel) {
    val subscriptions by viewModel.subscriptions.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val settings by viewModel.settings.collectAsState()
    var addOpen by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { addOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Создать подписку")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text("Подписки", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))

            KeyCard(
                key = settings.subscriptionKey,
                onLoad = { viewModel.importSubscriptionKey(it) },
            )

            Spacer(Modifier.height(16.dp))
            Text(
                "Мои подписки",
                style = MaterialTheme.typography.titleMedium,
                color = HappTextDim,
            )
            Spacer(Modifier.height(8.dp))

            if (groups.isEmpty() && subscriptions.isEmpty()) {
                Text(
                    "Подписок нет. Войдите по ключу выше, добавьте ссылку от поставщика или создайте подписку из своих серверов (+).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HappTextDim,
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(groups, key = { it.id }) { group ->
                    GroupCard(
                        group = group,
                        serverCount = group.profileIds.size,
                        onDelete = { viewModel.deleteGroup(group) },
                    )
                }
                items(subscriptions, key = { it.id }) { sub ->
                    SubscriptionCard(
                        subscription = sub,
                        onRefresh = { viewModel.refreshSubscription(sub) },
                        onDelete = { viewModel.deleteSubscription(sub) },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (addOpen) {
        CreateSubscriptionDialog(
            viewModel = viewModel,
            onDismiss = { addOpen = false },
        )
    }
}

@Composable
private fun CreateSubscriptionDialog(viewModel: MainViewModel, onDismiss: () -> Unit) {
    val profiles by viewModel.profiles.collectAsState()
    var mode by remember { mutableStateOf("servers") }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая подписка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mode == "servers",
                        onClick = { mode = "servers" },
                        label = { Text("Из серверов") },
                    )
                    FilterChip(
                        selected = mode == "url",
                        onClick = { mode = "url" },
                        label = { Text("По ссылке") },
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (mode == "servers") {
                    if (profiles.isEmpty()) {
                        Text(
                            "Сначала войдите по ключу или добавьте серверы вручную.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HappTextDim,
                        )
                    }
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(profiles, key = { it.id }) { profile ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Checkbox(
                                    checked = profile.id in selected,
                                    onCheckedChange = {
                                        selected = if (it) selected + profile.id else selected - profile.id
                                    },
                                )
                                Text(profile.title, maxLines = 1, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL подписки") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (mode == "servers") {
                        viewModel.createGroup(name, selected.toList())
                    } else {
                        viewModel.addSubscription(name, url.trim())
                    }
                    onDismiss()
                },
                enabled = if (mode == "servers") selected.isNotEmpty() else url.isNotBlank(),
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
private fun GroupCard(
    group: com.fox.vpn.store.ServerGroup,
    serverCount: Int,
    onDelete: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Локальная подписка · серверов: $serverCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = HappTextDim,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun KeyCard(key: String, onLoad: (String) -> Unit) {
    var value by remember(key) { mutableStateOf(key) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Key, contentDescription = null, tint = HappViolet)
                Text(
                    "  Вход по ключу",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                "Вставьте ключ, который выдал бот или администратор в Telegram — все серверы подписки добавятся сразу.",
                style = MaterialTheme.typography.bodyMedium,
                color = HappTextDim,
            )
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("Ключ FOX1-…") },
                placeholder = { Text("FOX1-…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { onLoad(value) }, enabled = value.isNotBlank()) {
                Text(if (key.isBlank()) "Войти по ключу" else "Добавить серверы из ключа")
            }
        }
    }
}

@Composable
private fun SubscriptionCard(
    subscription: Subscription,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        subscription.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${subscription.url.take(48)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = HappTextDim,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                }
            }
            Text(
                text = "Серверов: ${subscription.lastCount} · обновлено ${Format.ago(subscription.lastUpdated)}",
                style = MaterialTheme.typography.labelMedium,
                color = HappTextDim,
            )
        }
    }
}
