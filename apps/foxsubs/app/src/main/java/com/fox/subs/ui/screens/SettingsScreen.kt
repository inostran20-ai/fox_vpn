package com.fox.subs.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.fox.subs.ui.TextInputDialog
import com.fox.subs.vm.SubsViewModel

@Composable
fun SettingsScreen(navController: NavHostController, viewModel: SubsViewModel) {
    val settings by viewModel.settings.collectAsState()
    var baseUrl by remember(settings.subscriptionBaseUrl) { mutableStateOf(settings.subscriptionBaseUrl) }
    var businessName by remember(settings.businessName) { mutableStateOf(settings.businessName) }
    var botToken by remember(settings.botToken) { mutableStateOf(settings.botToken) }
    var adminChatId by remember(settings.adminChatId) { mutableStateOf(settings.adminChatId) }
    var exportOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    var exportText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.titleLarge)

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Планы и серверы", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { navController.navigate("plans") }) { Text("Планы") }
                    OutlinedButton(onClick = { navController.navigate("servers") }) { Text("Серверы") }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Подписочные ссылки", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Если у вас будет сервер, раздающий подписки (например https://panel.example.com/sub), укажите его базовый адрес — ссылка примет вид база/токен.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Базовый URL подписок") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it },
                    label = { Text("Название бизнеса") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = {
                    viewModel.saveSettings { s ->
                        s.copy(subscriptionBaseUrl = baseUrl.trim(), businessName = businessName.trim())
                    }
                    viewModel.notify("Сохранено")
                }) { Text("Сохранить") }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Telegram-бот", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Заявки и выдача ключей идут через Telegram-бота — отдельный сервер не нужен. Вкладка «Заявки» читает сообщения бота (Start от пользователей), ключи отправляются им напрямую.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = botToken,
                    onValueChange = { botToken = it },
                    label = { Text("Токен бота") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = adminChatId,
                    onValueChange = { adminChatId = it },
                    label = { Text("Chat ID администратора (для заявок из Fox VPN)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.saveSettings { s ->
                            s.copy(botToken = botToken.trim(), adminChatId = adminChatId.trim())
                        }
                        viewModel.notify("Сохранено")
                        viewModel.refreshBotStatus()
                    }) { Text("Сохранить и проверить") }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        exportText = viewModel.exportJson()
                        exportOpen = true
                    }) { Text("Экспорт") }
                    OutlinedButton(onClick = { importOpen = true }) { Text("Импорт") }
                }
                Text(
                    "Экспорт/импорт — это JSON со всеми планами, клиентами, серверами и подписками. Скопируйте его в надёжное место.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card {
            Column(Modifier.padding(16.dp)) {
                Text("О приложении", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Fox Subs 1.2.0 — выдача VPN-подписок через Telegram-бота: планы с трафиком и сроком, клиенты, самодостаточные ключи FOX1- и QR для Fox VPN.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (exportOpen) {
        TextInputDialog(
            title = "Экспорт (скопируйте JSON)",
            hint = "",
            initialText = exportText,
            confirmLabel = "Готово",
            onDismiss = { exportOpen = false },
            onConfirm = { exportOpen = false },
        )
    }
    if (importOpen) {
        TextInputDialog(
            title = "Импорт (вставьте JSON)",
            hint = "{\"plans\": …}",
            confirmLabel = "Импорт",
            onDismiss = { importOpen = false },
            onConfirm = { text ->
                importOpen = false
                val ok = viewModel.importJson(text)
                viewModel.notify(if (ok) "Данные восстановлены" else "Некорректный JSON")
            },
        )
    }
}
