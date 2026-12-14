package com.fox.subs.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fox.subs.ui.screens.ClientsScreen
import com.fox.subs.ui.screens.DashboardScreen
import com.fox.subs.ui.screens.PlansScreen
import com.fox.subs.ui.screens.RegistrationsScreen
import com.fox.subs.ui.screens.ServersScreen
import com.fox.subs.ui.screens.SettingsScreen
import com.fox.subs.ui.screens.SubscriptionDetailScreen
import com.fox.subs.ui.screens.SubscriptionsScreen
import com.fox.subs.vm.SubsViewModel

data class BottomItem(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun FoxSubsNavHost(viewModel: SubsViewModel) {
    val navController: NavHostController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val message by viewModel.snackbar.collectAsState()

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val items = listOf(
        BottomItem("dashboard", "Обзор", Icons.Filled.PieChart),
        BottomItem("requests", "Заявки", Icons.Filled.Notifications),
        BottomItem("subs", "Подписки", Icons.Filled.Subscriptions),
        BottomItem("clients", "Клиенты", Icons.Filled.People),
        BottomItem("settings", "Ещё", Icons.Filled.Settings),
    )
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                for (item in items) {
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = {
                            if (currentRoute != item.route) {
                                navController.navigate(item.route) {
                                    popUpTo("dashboard") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = androidx.compose.ui.Modifier.padding(padding),
        ) {
            composable("dashboard") { DashboardScreen(navController, viewModel) }
            composable("requests") { RegistrationsScreen(viewModel) }
            composable("subs") { SubscriptionsScreen(navController, viewModel) }
            composable("clients") { ClientsScreen(navController, viewModel) }
            composable("settings") { SettingsScreen(navController, viewModel) }
            composable("plans") { PlansScreen(navController, viewModel) }
            composable("servers") { ServersScreen(navController, viewModel) }
            composable("sub/{subscriptionId}") { entry ->
                SubscriptionDetailScreen(
                    navController,
                    viewModel,
                    subscriptionId = entry.arguments?.getString("subscriptionId"),
                )
            }
        }
    }
}
