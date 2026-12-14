package com.fox.vpn.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fox.vpn.ui.screens.EditProfileScreen
import com.fox.vpn.ui.screens.HomeScreen
import com.fox.vpn.ui.screens.QrScanScreen
import com.fox.vpn.ui.screens.ServersScreen
import com.fox.vpn.ui.screens.SettingsScreen
import com.fox.vpn.ui.screens.SubscriptionsScreen
import com.fox.vpn.vm.MainViewModel

data class BottomItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun FoxNavHost(navController: NavHostController, viewModel: MainViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message by viewModel.snackbar.collectAsState()

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeSnackbar()
        }
    }

    val items = listOf(
        BottomItem("home", "Главная", Icons.Filled.Home),
        BottomItem("servers", "Серверы", Icons.Filled.Public),
        BottomItem("subs", "Подписки", Icons.Filled.Subscriptions),
        BottomItem("settings", "Настройки", Icons.Filled.Settings),
    )
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in items.map { it.route }

    LaunchedEffect(Unit) {
        viewModel.autoUpdateSubscriptionsIfNeeded()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    for (item in items) {
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                if (currentRoute != item.route) {
                                    navController.navigate(item.route) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { androidx.compose.material3.Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") { HomeScreen(navController, viewModel) }
            composable("servers") { ServersScreen(navController, viewModel) }
            composable("subs") { SubscriptionsScreen(viewModel) }
            composable("settings") { SettingsScreen(viewModel) }
            composable("edit") { EditProfileScreen(navController, viewModel, profileId = null) }
            composable("edit/{profileId}") { entry ->
                EditProfileScreen(navController, viewModel, profileId = entry.arguments?.getString("profileId"))
            }
            composable("scan") { QrScanScreen(navController, viewModel) }
        }
    }
}
