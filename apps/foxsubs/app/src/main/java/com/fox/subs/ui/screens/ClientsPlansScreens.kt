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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.navigation.NavHostController
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.Client
import com.fox.subs.model.Plan
import com.fox.subs.vm.SubsViewModel

@Composable
fun ClientsScreen(navController: NavHostController, viewModel: SubsViewModel) {
    val clients by viewModel.clients.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    var editTarget by remember { mutableStateOf<Client?>(null) }
    var createOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Client?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить клиента")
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
            Text("Клиенты", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            if (clients.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Клиентов нет", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Добавьте клиента, затем выдайте ему подписку с планом и серверами.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(clients, key = { it.id }) { client ->
                    Card {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (client.contact.isNotBlank()) {
                                        Text(
                                            client.contact,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val count = subscriptions.count { it.clientId == client.id }
                                    Text(
                                        "подписок: $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { editTarget = client }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Изменить")
                                }
                                IconButton(onClick = { deleteTarget = client }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (createOpen) {
        ClientDialog(viewModel, null, onDismiss = { createOpen = false })
    }
    editTarget?.let { client ->
        ClientDialog(viewModel, client, onDismiss = { editTarget = null })
    }
    deleteTarget?.let { client ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить клиента?") },
            text = { Text(client.name) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteClient(client.id)
                    deleteTarget = null
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun ClientDialog(viewModel: SubsViewModel, existing: Client?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var contact by remember { mutableStateOf(existing?.contact ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Новый клиент" else "Изменить клиента") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Контакт (Telegram, e-mail)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val base = existing ?: Client(name = "")
                    viewModel.saveClient(base.copy(name = name.trim(), contact = contact.trim(), note = note.trim()))
                    onDismiss()
                },
                enabled = name.isNotBlank(),
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun PlansScreen(navController: NavHostController, viewModel: SubsViewModel) {
    val plans by viewModel.plans.collectAsState()
    var editTarget by remember { mutableStateOf<Plan?>(null) }
    var createOpen by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { createOpen = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить план")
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
            Text("Планы подписок", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Тариф: объём трафика, срок действия и цена.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            if (plans.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Планов нет", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Например: «Месяц» — 100 ГБ, 30 дней, 199 ₽.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(plans, key = { it.id }) { plan ->
                    Card {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(plan.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${SubscriptionLogic.formatTraffic(plan.trafficGb)} · ${plan.durationDays} дн · ${SubscriptionLogic.formatPrice(plan.price)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (plan.description.isNotBlank()) {
                                        Text(
                                            plan.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(onClick = { editTarget = plan }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Изменить")
                                }
                                IconButton(onClick = { viewModel.deletePlan(plan.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (createOpen) {
        PlanDialog(viewModel, null, onDismiss = { createOpen = false })
    }
    editTarget?.let { plan ->
        PlanDialog(viewModel, plan, onDismiss = { editTarget = null })
    }
}

@Composable
private fun PlanDialog(viewModel: SubsViewModel, existing: Plan?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var traffic by remember { mutableStateOf(existing?.trafficGb?.toString() ?: "100") }
    var days by remember { mutableStateOf(existing?.durationDays?.toString() ?: "30") }
    var price by remember { mutableStateOf(existing?.price?.toString() ?: "199") }
    var description by remember { mutableStateOf(existing?.description ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Новый план" else "Изменить план") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = traffic,
                    onValueChange = { traffic = it.filter { c -> c.isDigit() } },
                    label = { Text("Трафик, ГБ (0 — безлимит)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = days,
                    onValueChange = { days = it.filter { c -> c.isDigit() } },
                    label = { Text("Срок, дней") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.replace(',', '.') },
                    label = { Text("Цена, ₽") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Описание") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val base = existing ?: Plan(name = "")
                    viewModel.savePlan(
                        base.copy(
                            name = name.trim(),
                            trafficGb = traffic.toIntOrNull() ?: 0,
                            durationDays = days.toIntOrNull() ?: 30,
                            price = price.toDoubleOrNull() ?: 0.0,
                            description = description.trim(),
                        )
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank() && (days.toIntOrNull() ?: 0) > 0,
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
