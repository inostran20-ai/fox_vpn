package com.fox.subs.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.fox.subs.logic.SubscriptionLogic
import com.fox.subs.model.SubStatus
import com.fox.subs.ui.theme.FoxOrange
import com.fox.subs.ui.theme.Teal
import com.fox.subs.ui.theme.TealDark
import com.fox.subs.ui.theme.White
import com.fox.subs.vm.SubsViewModel

@Composable
fun DashboardScreen(navController: NavHostController, viewModel: SubsViewModel) {
    val plans by viewModel.plans.collectAsState()
    val clients by viewModel.clients.collectAsState()
    val servers by viewModel.servers.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()

    val now = System.currentTimeMillis()
    val active = subscriptions.count { viewModel.statusOf(it) == SubStatus.ACTIVE }
    val expiringSoon = subscriptions.count {
        viewModel.statusOf(it) == SubStatus.ACTIVE && it.expiresAt - now < 7 * SubscriptionLogic.DAY_MS
    }
    val monthly = subscriptions.filter { viewModel.statusOf(it) == SubStatus.ACTIVE }
        .sumOf { viewModel.plan(it.planId)?.price ?: 0.0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(listOf(Teal, TealDark)),
                    shape = MaterialTheme.shapes.extraLarge,
                )
                .padding(24.dp),
        ) {
            Column {
                Text("Fox Subs", color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Выдача и контроль VPN-подписок",
                    color = White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Активные", "$active", Modifier.weight(1f), Teal)
            StatCard("Истекают ≤7д", "$expiringSoon", Modifier.weight(1f), FoxOrange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Клиенты", "${clients.size}", Modifier.weight(1f), TealDark)
            StatCard("Серверы", "${servers.size}", Modifier.weight(1f), TealDark)
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Доход активных подписок", style = MaterialTheme.typography.titleMedium)
                Text(
                    SubscriptionLogic.formatPrice(monthly),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Teal,
                )
                Text(
                    "по текущим ценам планов",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text("Управление", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NavCard("Планы", "трафик · срок · цена", Modifier.weight(1f)) {
                navController.navigate("plans")
            }
            NavCard("Серверы", "конфигурации для выдачи", Modifier.weight(1f)) {
                navController.navigate("servers")
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, accent: Color) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NavCard(title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
