package com.fox.subs.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.ui.QrShowDialog
import com.fox.subs.ui.theme.statusColor
import com.fox.subs.vm.SubsViewModel

@Composable
fun SubscriptionDetailScreen(
    navController: NavHostController,
    viewModel: SubsViewModel,
    subscriptionId: String?,
) {
    val subscriptions by viewModel.subscriptions.collectAsState()
    val servers by viewModel.servers.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val subscription = subscriptions.firstOrNull { it.id == subscriptionId }

    if (subscription == null) {
        Column(Modifier.padding(24.dp)) {
            TextButton(onClick = { navController.popBackStack() }) { Text("Назад") }
            Text("Подписка не найдена")
        }
        return
    }

    val client = viewModel.client(subscription.clientId)
    val plan = viewModel.plan(subscription.planId)
    val status = viewModel.statusOf(subscription)
    val payload = viewModel.payloadOf(subscription)
    val link = SubscriptionLogic.subscriptionUrl(settings.subscriptionBaseUrl, subscription.token)
    var qrOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
            Column {
                Text(client?.name ?: "Клиент", style = MaterialTheme.typography.titleLarge)
                Text(
                    "план: ${plan?.name ?: "?"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(
                    onClick = {},
                    label = { Text(statusLabel(status), color = statusColor(status)) },
                )
                Info("Выдана: ${formatDate(subscription.createdAt)}")
                Info("Действует до: ${formatDate(subscription.expiresAt)} (${SubscriptionLogic.remainingDays(subscription)} дн)")
                val remaining = viewModel.remainingTrafficMb(subscription)
                Info(
                    if (remaining == null) "Трафик: безлимит"
                    else "Осталось трафика: ${remaining / 1024.0} ГБ"
                )
                Info("Использовано: ${SubscriptionLogic.formatTraffic((subscription.trafficUsedMb / 1024L).toInt())}")
                if (subscription.note.isNotBlank()) Info("Заметка: ${subscription.note}")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Выдача клиенту", style = MaterialTheme.typography.titleMedium)
                if (link.isNotBlank()) {
                    Text("Ссылка: $link", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        copy(context, link)
                    }) { Text("Копировать ссылку") }
                }
                Button(
                    onClick = { qrOpen = true },
                    enabled = payload.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Показать QR с конфигурацией") }
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, payload)
                            putExtra(Intent.EXTRA_SUBJECT, "Ваша подписка Fox VPN")
                        }
                        context.startActivity(Intent.createChooser(send, "Отправить подписку"))
                    },
                    enabled = payload.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Отправить конфиг текстом") }
                OutlinedButton(
                    onClick = { copy(context, payload) },
                    enabled = payload.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Копировать base64-конфиг") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Действия", style = MaterialTheme.typography.titleMedium)
                Text("Продлить на:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 14, 30, 90).forEach { days ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.extendSubscription(subscription, days)
                                viewModel.notify("Продлено на $days дн")
                            },
                            label = { Text("+${days}д") },
                        )
                    }
                }
                Text("Добавить трафик:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 50, 100).forEach { gb ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.addTraffic(subscription, gb)
                                viewModel.notify("+$gb ГБ")
                            },
                            label = { Text("+$gb ГБ") },
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {
                            viewModel.resetTraffic(subscription)
                            viewModel.notify("Счётчик трафика сброшен")
                        },
                        label = { Text("Сброс") },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.setSuspended(subscription, !subscription.suspended)
                    }) {
                        Text(if (subscription.suspended) "Возобновить" else "Приостановить")
                    }
                    TextButton(onClick = {
                        viewModel.deleteSubscription(subscription.id)
                        navController.popBackStack()
                    }) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Серверы в подписке", style = MaterialTheme.typography.titleMedium)
                if (servers.isEmpty()) {
                    Text(
                        "Серверы не заданы. Добавьте их в разделе «Серверы».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                servers.forEach { server ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = server.id in subscription.serverIds,
                            onClick = { viewModel.toggleServerIn(subscription, server.id) },
                            label = { Text(server.name, maxLines = 1, fontWeight = FontWeight.Medium) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (qrOpen) {
        QrShowDialog(
            title = "Конфигурация для ${client?.name ?: "клиента"}",
            content = payload,
            subtitle = "В Fox VPN: «Серверы → Вставить текст» или сканируйте QR из подписки",
            onDismiss = { qrOpen = false },
        )
    }
}

@Composable
private fun Info(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

private fun copy(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("FoxSubs", text))
    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
}
