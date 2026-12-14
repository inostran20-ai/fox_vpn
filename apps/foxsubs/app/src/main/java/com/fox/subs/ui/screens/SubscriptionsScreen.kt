@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.navigation.NavHostController
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.SubStatus
import com.fox.subs.ui.theme.statusColor
import com.fox.subs.vm.SubsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionsScreen(navController: NavHostController, viewModel: SubsViewModel) {
    val subscriptions by viewModel.subscriptions.collectAsState()
    var filter by remember { mutableStateOf<SubStatus?>(null) }
    var createOpen by remember { mutableStateOf(false) }

    val filtered = subscriptions.filter { filter == null || viewModel.statusOf(it) == filter }
        .sortedByDescending { it.createdAt }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Выдать подписку")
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
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = filter == null,
                    onClick = { filter = null },
                    label = { Text("Все") },
                )
                SubStatus.entries.forEach { status ->
                    FilterChip(
                        selected = filter == status,
                        onClick = { filter = if (filter == status) null else status },
                        label = { Text(statusLabel(status)) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Подписок нет", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Нажмите «+», чтобы выдать подписку клиенту: выберите клиента, план и серверы.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { sub ->
                    SubscriptionRow(
                        viewModel = viewModel,
                        subscriptionId = sub.id,
                        onClick = { navController.navigate("sub/${sub.id}") },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (createOpen) {
        CreateSubscriptionDialog(viewModel, onDismiss = { createOpen = false })
    }
}

@Composable
private fun SubscriptionRow(
    viewModel: SubsViewModel,
    subscriptionId: String,
    onClick: () -> Unit,
) {
    val subscription = viewModel.subscriptions.value.firstOrNull { it.id == subscriptionId } ?: return
    val client = viewModel.client(subscription.clientId)
    val plan = viewModel.plan(subscription.planId)
    val status = viewModel.statusOf(subscription)

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        client?.name ?: "Клиент удалён",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${plan?.name ?: "?"} · до ${formatDate(subscription.expiresAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AssistChip(
                    onClick = onClick,
                    label = { Text(statusLabel(status), color = statusColor(status)) },
                )
            }
        }
    }
}

@Composable
private fun CreateSubscriptionDialog(viewModel: SubsViewModel, onDismiss: () -> Unit) {
    val plans by viewModel.plans.collectAsState()
    val clients by viewModel.clients.collectAsState()
    val servers by viewModel.servers.collectAsState()
    var clientId by remember { mutableStateOf(clients.firstOrNull()?.id ?: "") }
    var planId by remember { mutableStateOf(plans.firstOrNull()?.id ?: "") }
    var note by remember { mutableStateOf("") }
    var selectedServers by remember { mutableStateOf(setOf<String>()) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выдать подписку") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (clients.isEmpty()) {
                    Text("Сначала добавьте клиента на вкладке «Клиенты».")
                } else {
                    Text("Клиент", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        clients.forEach { client ->
                            FilterChip(
                                selected = clientId == client.id,
                                onClick = { clientId = client.id },
                                label = { Text(client.name) },
                            )
                        }
                    }
                    Text("План", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        plans.forEach { plan ->
                            FilterChip(
                                selected = planId == plan.id,
                                onClick = { planId = plan.id },
                                label = { Text("${plan.name} · ${SubscriptionLogic.formatTraffic(plan.trafficGb)} · ${SubscriptionLogic.formatPrice(plan.price)}") },
                            )
                        }
                    }
                    Text(
                        "Серверы (пусто = все текущие)",
                        style = MaterialTheme.typography.labelLarge,
                    )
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
                    androidx.compose.material3.OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Заметка") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    viewModel.createSubscription(clientId, planId, selectedServers.toList(), note)
                },
                enabled = clients.isNotEmpty() && plans.isNotEmpty() && clientId.isNotBlank() && planId.isNotBlank(),
            ) { Text("Выдать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

fun statusLabel(status: SubStatus): String = when (status) {
    SubStatus.ACTIVE -> "активна"
    SubStatus.EXPIRED -> "истекла"
    SubStatus.EXHAUSTED -> "трафик"
    SubStatus.SUSPENDED -> "пауза"
}

fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(timestamp))
