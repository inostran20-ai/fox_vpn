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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.Registration
import com.fox.subs.ui.QrShowDialog
import com.fox.subs.ui.theme.FoxOrange
import com.fox.subs.ui.theme.Green
import com.fox.subs.vm.SubsViewModel
import kotlinx.coroutines.delay

@Composable
fun RegistrationsScreen(viewModel: SubsViewModel) {
    val registrations by viewModel.registrations.collectAsState()
    var issueTarget by remember { mutableStateOf<Registration?>(null) }
    var issuedKey by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    androidx.compose.runtime.LaunchedEffect(lifecycleOwner) {
        while (true) {
            viewModel.refreshRegistrations()
            delay(20_000L)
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
                    "Пользователи Fox VPN, ожидующие ключ (обновляется каждые 20 сек)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { viewModel.refreshRegistrations() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
            }
        }
        Spacer(Modifier.height(10.dp))

        if (registrations.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Заявок нет", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Когда пользователь впишет свой ник в Telegram в приложении Fox VPN, он появится здесь.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(registrations, key = { it.id }) { reg ->
                RegistrationCard(
                    registration = reg,
                    onIssue = { issueTarget = reg },
                )
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    issueTarget?.let { reg ->
        IssueKeyDialog(viewModel, reg, onDone = { key ->
            issueTarget = null
            if (key.isNotBlank()) issuedKey = key
        })
    }

    issuedKey?.let { key ->
        QrShowDialog(
            title = "Ключ выдан",
            content = key,
            subtitle = "Отправьте этот ключ пользователю в Telegram — он введёт его в Fox VPN → Подписки → «Подписка по ключу»",
            onDismiss = { issuedKey = null },
        )
    }
}

@Composable
private fun RegistrationCard(registration: Registration, onIssue: () -> Unit) {
    val issued = registration.status == "issued"
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (issued) MaterialTheme.colorScheme.surfaceVariant
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "@${registration.tg_username}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "заявка: ${formatDate(registration.created_at)}" +
                            (if (registration.device.isNotBlank()) " · ${registration.device}" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            if (issued) "выдан: ${registration.key}" else "ожидает",
                            color = if (issued) Green else FoxOrange,
                        )
                    },
                )
            }
            if (!issued) {
                TextButton(onClick = onIssue) { Text("Выдать ключ") }
            }
        }
    }
}

@Composable
private fun IssueKeyDialog(
    viewModel: SubsViewModel,
    registration: Registration,
    onDone: (String) -> Unit,
) {
    val plans by viewModel.plans.collectAsState()
    val servers by viewModel.servers.collectAsState()
    var planId by remember { mutableStateOf(plans.firstOrNull()?.id ?: "") }
    var selectedServers by remember { mutableStateOf(servers.map { it.id }.toSet()) }

    val plan = viewModel.plan(planId)

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onDone("") },
        title = { Text("Выдать ключ @${registration.tg_username}") },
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
                        registration = registration,
                        serverIds = selectedServers.toList(),
                        durationDays = plan?.durationDays ?: 30,
                    ) { key ->
                        if (key.isNotBlank()) onDone(key)
                    }
                },
                enabled = servers.isNotEmpty() && plan != null,
            ) { Text("Выдать") }
        },
        dismissButton = {
            TextButton(onClick = { onDone("") }) { Text("Отмена") }
        },
    )
}
