package com.fox.vpn.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.fox.vpn.core.FoxVpnService
import com.fox.vpn.core.TrafficStats
import com.fox.vpn.core.VpnState
import com.fox.vpn.model.Profile
import com.fox.vpn.ui.Format
import com.fox.vpn.ui.theme.HappBackground
import com.fox.vpn.ui.theme.HappBlue
import com.fox.vpn.ui.theme.HappMint
import com.fox.vpn.ui.theme.HappSurface
import com.fox.vpn.ui.theme.HappSurfaceHigh
import com.fox.vpn.ui.theme.HappText
import com.fox.vpn.ui.theme.HappTextDim
import com.fox.vpn.ui.theme.HappViolet
import com.fox.vpn.ui.theme.FoxOrange
import com.fox.vpn.ui.theme.FoxOrangeDark
import com.fox.vpn.ui.theme.FoxWhite
import com.fox.vpn.vm.MainViewModel

@Composable
fun HomeScreen(navController: NavHostController, viewModel: MainViewModel) {
    val profiles by viewModel.profiles.collectAsState()
    val activeId by viewModel.activeId.collectAsState()
    val vpnState by viewModel.vpnState.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val context = LocalContext.current

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    fun requestConnect(profile: Profile) {
        viewModel.selectProfile(profile)
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            viewModel.setPendingProfile(profile)
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            viewModel.startVpn(profile)
        }
    }

    val activeProfile = profiles.firstOrNull { it.id == activeId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(12.dp))

        HeroCard(
            state = vpnState,
            profile = activeProfile,
            stats = stats,
            onToggle = {
                when (vpnState) {
                    is VpnState.Running, is VpnState.Starting -> viewModel.stopVpn()
                    else -> activeProfile?.let { requestConnect(it) }
                        ?: viewModel.notify("Сначала выберите сервер")
                }
            },
        )

        val failure = (vpnState as? VpnState.Failed)?.message
        if (failure != null) {
            Text(
                text = "Ошибка: $failure",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Доступные направления",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Все ${profiles.size}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable { navController.navigate("servers") },
            )
        }

        if (profiles.isEmpty()) {
            EmptyHint(
                onScan = { navController.navigate("scan") },
                onServers = { navController.navigate("servers") },
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(profiles.take(10)) { profile ->
                    DestinationCard(profile = profile) {
                        if (vpnState is VpnState.Running) {
                            viewModel.stopVpn()
                            viewModel.selectProfile(profile)
                        } else {
                            requestConnect(profile)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    state: VpnState,
    profile: Profile?,
    stats: TrafficStats,
    onToggle: () -> Unit,
) {
    val connected = state is VpnState.Running
    val starting = state is VpnState.Starting
    val failed = state is VpnState.Failed
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    listOf(Color(0xFF1B1630), Color(0xFF141B2E))
                ),
                shape = MaterialTheme.shapes.extraLarge,
            )
            .padding(vertical = 28.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = when {
                    connected -> "Защищено"
                    starting -> "Подключение…"
                    failed -> "Ошибка соединения"
                    else -> "Не защищено"
                },
                color = if (connected) HappMint else HappText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = profile?.let { "${it.flagEmoji} ${it.title}" } ?: "Выберите сервер",
                color = HappTextDim,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
            )
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .background(
                        brush = Brush.linearGradient(
                            if (connected) listOf(HappMint, HappBlue) else listOf(HappViolet, HappBlue)
                        ),
                        shape = CircleShape,
                    )
                    .padding(5.dp)
                    .background(HappBackground, CircleShape)
                    .padding(10.dp)
                    .background(
                        brush = Brush.linearGradient(listOf(HappSurfaceHigh, HappSurface)),
                        shape = CircleShape,
                    )
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                if (starting) {
                    CircularProgressIndicator(color = HappViolet)
                } else {
                    Icon(
                        imageVector = if (connected) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = if (connected) "Отключить" else "Подключить",
                        tint = if (connected) HappMint else HappViolet,
                        modifier = Modifier.size(52.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                StatChip("↑", Format.bytes(stats.uplinkBytes))
                StatChip("↓", Format.bytes(stats.downlinkBytes))
                StatChip("⚡", if (connected) "онлайн" else if (starting) "…" else "офлайн")
            }
        }
    }
}

@Composable
private fun StatChip(icon: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, color = FoxWhite, fontSize = 16.sp)
        Text(
            text = value,
            color = FoxWhite,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DestinationCard(profile: Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(180.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(profile.flagEmoji, fontSize = 32.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = profile.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${profile.protocol.name} · ${profile.address}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = profile.network + (if (profile.security == "tls") " + tls" else ""),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun EmptyHint(onScan: () -> Unit, onServers: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Нет серверов", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Импортируйте конфигурацию vless:// или ss:// через QR-код, буфер обмена или подписку.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(onClick = onScan, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Text(
                        "Сканировать QR",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Card(onClick = onServers, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Text(
                        "Открыть серверы",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}
