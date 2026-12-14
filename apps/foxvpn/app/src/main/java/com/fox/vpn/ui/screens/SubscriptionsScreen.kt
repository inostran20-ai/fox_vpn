package com.fox.vpn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
    val settings by viewModel.settings.collectAsState()
    var addOpen by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { addOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить подписку")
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

            RegistrationCard(
                tgUsername = settings.tgUsername,
                onRegister = { viewModel.registerViaBot(it) },
            )

            Spacer(Modifier.height(12.dp))

            KeyCard(
                key = settings.subscriptionKey,
                onLoad = { viewModel.importSubscriptionKey(it) },
            )

            Spacer(Modifier.height(16.dp))
            Text(
                "Подписки по ссылке",
                style = MaterialTheme.typography.titleMedium,
                color = HappTextDim,
            )
            Spacer(Modifier.height(8.dp))

            if (subscriptions.isEmpty()) {
                Text(
                    "Пока нет подписок. Вставьте ссылку от поставщика или используйте ключ выше.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HappTextDim,
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { addOpen = false },
            title = { Text("Новая подписка") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Название") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL подписки") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        addOpen = false
                        viewModel.addSubscription(name, url.trim())
                    },
                    enabled = url.isNotBlank(),
                ) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = { addOpen = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun RegistrationCard(tgUsername: String, onRegister: (String) -> Unit) {
    var username by remember(tgUsername) { mutableStateOf(tgUsername) }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Key, contentDescription = null, tint = HappViolet)
                Spacer(Modifier.height(0.dp))
                Text(
                    "  Регистрация",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (tgUsername.isBlank()) {
                Text(
                    "Впишите свой ник в Telegram — заявка уйдёт администратору прямо в Telegram, без сервера. Ключ придёт вам от администратора или бота.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HappTextDim,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Ник в Telegram, например @ivan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { onRegister(username) }, enabled = username.isNotBlank()) {
                    Text("Отправить заявку")
                }
            } else {
                Text(
                    "Вы зарегистрированы как @$tgUsername.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Вставьте ключ от администратора в поле ниже — подписка добавится сразу.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HappMint,
                )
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
            Text("Подписка по ключу", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("Ключ FOX1-… от администратора") },
                placeholder = { Text("FOX1-…") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { onLoad(value) }, enabled = value.isNotBlank()) {
                Text(if (key.isBlank()) "Добавить подписку по ключу" else "Добавить серверы из ключа")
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
