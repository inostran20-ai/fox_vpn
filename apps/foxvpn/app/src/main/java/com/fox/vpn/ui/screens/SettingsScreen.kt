package com.fox.vpn.ui.screens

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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.fox.vpn.store.Settings
import com.fox.vpn.vm.MainViewModel

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsState()
    var dns by remember(settings.remoteDns) { mutableStateOf(settings.remoteDns) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Настройки", style = MaterialTheme.typography.titleLarge)

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Тема", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Settings.THEME_SYSTEM to "Системная",
                        Settings.THEME_LIGHT to "Светлая",
                        Settings.THEME_DARK to "Тёмная",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Соединение", style = MaterialTheme.typography.titleMedium)
                SettingSwitch(
                    title = "Разрешить небезопасный TLS",
                    subtitle = "allowInsecure для всех серверов по умолчанию",
                    checked = settings.allowInsecure,
                    onChange = { viewModel.updateSettings { s -> s.copy(allowInsecure = it) } },
                )
                SettingSwitch(
                    title = "Mux (мультиплексирование)",
                    subtitle = "Ускоряет открытие соединений, несовместим с некоторыми серверами",
                    checked = settings.muxEnabled,
                    onChange = { viewModel.updateSettings { s -> s.copy(muxEnabled = it) } },
                )
                OutlinedTextField(
                    value = dns,
                    onValueChange = { dns = it },
                    label = { Text("Удалённый DNS") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    if (dns.isNotBlank()) {
                        viewModel.updateSettings { s -> s.copy(remoteDns = dns.trim()) }
                        viewModel.notify("DNS сохранён")
                    }
                }) { Text("Сохранить DNS") }
            }
        }

        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Telegram-бот", style = MaterialTheme.typography.titleMedium)
                SettingSwitch(
                    title = "Обновлять при запуске",
                    subtitle = "Автообновление подписок старше часа",
                    checked = settings.autoUpdateSubscriptions,
                    onChange = { viewModel.updateSettings { s -> s.copy(autoUpdateSubscriptions = it) } },
                )
                Text(
                    "Регистрация и выдача ключей идут через Telegram-бота — отдельный сервер не нужен.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                var botToken by remember(settings.botToken) { mutableStateOf(settings.botToken) }
                var adminChatId by remember(settings.adminChatId) { mutableStateOf(settings.adminChatId) }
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
                    label = { Text("Chat ID администратора") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        viewModel.updateSettings { s ->
                            s.copy(botToken = botToken.trim(), adminChatId = adminChatId.trim())
                        }
                        viewModel.notify("Настройки бота сохранены")
                    }) { Text("Сохранить") }
                    TextButton(onClick = { viewModel.checkBot() }) { Text("Проверить бота") }
                }
            }
        }

        Card {
            Column(Modifier.padding(16.dp)) {
                Text("О приложении", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Fox VPN 1.2.1 · ядро Xray (libv2ray).\nПоддержка vless, vmess, trojan, shadowsocks; TLS, Reality, WS, gRPC.\nЗащита: R8-обфускация кода, настройки шифруются AES-GCM (Android Keystore).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
