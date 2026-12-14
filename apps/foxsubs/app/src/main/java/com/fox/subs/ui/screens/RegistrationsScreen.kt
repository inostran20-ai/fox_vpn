package com.fox.subs.ui.screens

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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.BotUser
import com.fox.subs.ui.QrCodeUtils
import com.fox.subs.ui.theme.FoxOrange
import com.fox.subs.ui.theme.Green
import com.fox.subs.vm.SubsViewModel
import kotlinx.coroutines.delay

@Composable
fun RegistrationsScreen(viewModel: SubsViewModel) {
    val botUsers by viewModel.botUsers.collectAsState()
    val botStatus by viewModel.botStatus.collectAsState()
    var issueTarget by remember { mutableStateOf<BotUser?>(null) }
    var issuedKey by remember { mutableStateOf<String?>(null) }
    var issuedFor by remember { mutableStateOf<BotUser?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    androidx.compose.runtime.LaunchedEffect(lifecycleOwner) {
        viewModel.refreshBotStatus()
        while (true) {
            val received = viewModel.pollBotUpdates()
            if (!received) delay(5_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Заявки", style = MaterialTheme.typography.titleLarge)
                Text(
                    botStatus.ifBlank { "Ждём сообщения от пользователей бота…" },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (botStatus.startsWith("Бот @")) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { viewModel.refreshBotStatus() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
            }
        }
        Spacer(Modifier.height(10.dp))

        if (botUsers.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Пользователей пока нет", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Пользователь отправляет заявку в приложении Fox VPN, затем открывает вашего бота в Telegram и нажимает Start — после этого он появится здесь, и вы сможете отправить ему ключ прямо из этого приложения.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(botUsers, key = { it.chatId }) { user ->
                BotUserCard(user = user, onIssue = { issueTarget = user })
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    issueTarget?.let { user ->
        IssueKeyDialog(viewModel, user, onDone = { key ->
            if (key.isNotBlank()) {
                issuedKey = key
                issuedFor = user
            }
            issueTarget = null
        })
    }

    issuedKey?.let { key ->
        IssuedKeyDialog(
            viewModel = viewModel,
            user = issuedFor,
            key = key,
            onDismiss = {
                issuedKey = null
                issuedFor = null
            },
        )
    }
}

@Composable
private fun BotUserCard(user: BotUser, onIssue: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        user.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "ID ${user.chatId} · писал ${formatSeenAt(user.lastSeenAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (user.lastText.isNotBlank()) {
                        Text(
                            user.lastText.take(80),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                AssistChip(onClick = {}, label = { Text("готов к выдаче", color = FoxOrange) })
            }
            Button(onClick = onIssue) { Text("Выдать ключ") }
        }
    }
}

@Composable
private fun IssueKeyDialog(
    viewModel: SubsViewModel,
    user: BotUser,
    onDone: (String) -> Unit,
) {
    val plans by viewModel.plans.collectAsState()
    val servers by viewModel.servers.collectAsState()
    var planId by remember { mutableStateOf(plans.firstOrNull()?.id ?: "") }
    var selectedServers by remember { mutableStateOf(servers.map { it.id }.toSet()) }

    val plan = viewModel.plan(planId)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onDone("") },
        title = { Text("Выдать ключ ${user.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (servers.isEmpty()) {
                    Text("Сначала импортируйте серверы в разделе «Серверы».")
                } else {
                    Text("Тариф", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        plans.forEach { p ->
                            FilterChip(
                                selected = planId == p.id,
                                onClick = { planId = p.id },
                                label = {
                                    Text("${p.name} · ${p.durationDays} дн · ${SubscriptionLogic.formatPrice(p.price)}")
                                },
                            )
                        }
                    }
                    Text("Серверы в подписке", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        servers.forEach { server ->
                            FilterChip(
                                selected = server.id in selectedServers,
                                onClick = {
                                    selectedServers =
                                        if (server.id in selectedServers) selectedServers - server.id
                                        else selectedServers + server.id
                                },
                                label = { Text(server.name, maxLines = 1) },
                            )
                        }
                    }
                    Text(
                        "Подписка: ${plan?.durationDays ?: 0} дн, трафик ${SubscriptionLogic.formatTraffic(plan?.trafficGb ?: 0)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.issueKey(
                        planName = plan?.name ?: "",
                        serverIds = selectedServers.toList(),
                        durationDays = plan?.durationDays ?: 30,
                    ) { key -> onDone(key) }
                },
                enabled = servers.isNotEmpty() && plan != null,
            ) { Text("Выдать") }
        },
        dismissButton = {
            TextButton(onClick = { onDone("") }) { Text("Отмена") }
        },
    )
}

@Composable
private fun IssuedKeyDialog(
    viewModel: SubsViewModel,
    user: BotUser?,
    key: String,
    onDismiss: () -> Unit,
) {
    var sending by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ключ выдан", maxLines = 2) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val bitmap = remember(key) { QrCodeUtils.generate(key) }
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR-код ключа",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    key,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 4,
                )
                Text(
                    "Пользователь вставляет его в Fox VPN → Подписки → «Подписка по ключу».",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = user != null && !sending,
                onClick = {
                    sending = true
                    val target = user
                    if (target != null) {
                        viewModel.sendKeyToUser(target, key) { sending = false }
                    } else {
                        sending = false
                    }
                },
            ) { Text(if (sending) "Отправляю…" else "Отправить пользователю в TG") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}

private fun formatSeenAt(epochMs: Long): String =
    java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(epochMs))
