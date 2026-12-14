package com.fox.vpn.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.fox.vpn.model.Profile
import com.fox.vpn.parser.ShareLinkBuilder
import com.fox.vpn.ui.Format
import com.fox.vpn.ui.QrShowDialog
import com.fox.vpn.vm.MainViewModel
import kotlinx.coroutines.launch

@Composable
fun ServersScreen(navController: NavHostController, viewModel: MainViewModel) {
    val profiles by viewModel.profiles.collectAsState()
    val activeId by viewModel.activeId.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var search by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var addDialogOpen by remember { mutableStateOf(false) }
    var qrProfile by remember { mutableStateOf<Profile?>(null) }
    var confirmDelete by remember { mutableStateOf<Profile?>(null) }
    var pings by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    val filtered = profiles.filter {
        search.isBlank() || it.title.contains(search, ignoreCase = true) ||
            it.address.contains(search, ignoreCase = true)
    }

    Scaffold(
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Добавить")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Вставить из буфера") },
                        onClick = {
                            menuOpen = false
                            val text = clipboardText(context)
                            if (text.isNullOrBlank()) viewModel.notify("Буфер обмена пуст")
                            else viewModel.addFromText(text)
                        },
                        leadingIcon = { Icon(Icons.Filled.ContentPaste, null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Сканировать QR") },
                        onClick = {
                            menuOpen = false
                            navController.navigate("scan")
                        },
                        leadingIcon = { Icon(Icons.Filled.QrCodeScanner, null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Ввести вручную") },
                        onClick = {
                            menuOpen = false
                            navController.navigate("edit")
                        },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                    )
                    DropdownMenuItem(
                        text = { Text("Вставить текст") },
                        onClick = {
                            menuOpen = false
                            addDialogOpen = true
                        },
                        leadingIcon = { Icon(Icons.Filled.Notes, null) },
                    )
                }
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
            Text("Серверы", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Поиск по имени или адресу") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filtered, key = { it.id }) { profile ->
                    ServerCard(
                        profile = profile,
                        active = profile.id == activeId,
                        ping = pings[profile.id],
                        onClick = { viewModel.selectProfile(profile) },
                        onPing = {
                            scope.launch {
                                pings = pings + (profile.id to viewModel.measureTcpPing(profile))
                            }
                        },
                        onShareQr = { qrProfile = profile },
                        onEdit = { navController.navigate("edit/${profile.id}") },
                        onDelete = { confirmDelete = profile },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }

    if (addDialogOpen) {
        TextImportDialog(
            title = "Импорт конфигураций",
            hint = "Вставьте ссылки vless://, ss://, vmess://, trojan:// или base64-подписку",
            onDismiss = { addDialogOpen = false },
            onConfirm = { text ->
                addDialogOpen = false
                viewModel.addFromText(text)
            },
        )
    }

    qrProfile?.let { profile ->
        QrShowDialog(
            title = profile.title,
            content = ShareLinkBuilder.build(profile),
            onCopy = { copyToClipboard(context, "FoxVPN", it) },
            onDismiss = { qrProfile = null },
        )
    }

    confirmDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Удалить сервер?") },
            text = { Text(profile.title) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteProfile(profile)
                    confirmDelete = null
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun ServerCard(
    profile: Profile,
    active: Boolean,
    ping: Int?,
    onClick: () -> Unit,
    onPing: () -> Unit,
    onShareQr: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile.flagEmoji, fontSize = 26.sp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.title + if (active) "  • активен" else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${profile.protocol.name} · ${profile.address}:${profile.port}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPing) {
                            Icon(Icons.Filled.Speed, contentDescription = "Пинг")
                        }
                        Text(
                            text = Format.ping(ping ?: -1),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onShareQr) {
                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("QR")
                }
                TextButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Изм.")
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun TextImportDialog(
    title: String,
    hint: String,
    initialText: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(hint) },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Импорт") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
fun QrShowDialog(
    title: String,
    content: String,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val bitmap = remember(content) { com.fox.vpn.ui.QrCodeUtils.generate(content) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR-код",
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text("Не удалось построить QR")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCopy(content) }) { Text("Копировать ссылку") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}

fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return manager.primaryClip?.getItemAt(0)?.text?.toString()
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
}
