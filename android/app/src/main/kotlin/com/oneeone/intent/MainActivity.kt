package com.oneeone.intent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.oneeone.intent.feature.health.HealthScreen
import com.oneeone.intent.feature.inbox.InboxDetailScreen
import com.oneeone.intent.feature.inbox.InboxScreen
import com.oneeone.intent.feature.onboarding.OnboardingScreen
import com.oneeone.intent.feature.rules.RuleCreateScreen
import com.oneeone.intent.feature.rules.RulesScreen
import com.oneeone.intent.ui.HomeScreen
import com.oneeone.intent.ui.IntentTheme
import com.oneeone.intent.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IntentTheme {
                IntentApp()
            }
        }
    }
}

private data class TopDestination(val route: String, val label: String, val icon: ImageVector)

@Composable
fun IntentApp(mainViewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val destinations = listOf(
        TopDestination("home", "首页", Icons.Filled.Home),
        TopDestination("rules", "规则", Icons.Filled.List),
        TopDestination("inbox", "收纳箱", Icons.Filled.Notifications),
        TopDestination("health", "状态", Icons.Filled.CheckCircle),
        TopDestination("settings", "设置", Icons.Filled.Settings),
    )
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route

    val healthState by mainViewModel.healthState.collectAsStateWithLifecycle()
    val rules by mainViewModel.rules.collectAsStateWithLifecycle()
    val records by mainViewModel.records.collectAsStateWithLifecycle()
    val draft by mainViewModel.draft.collectAsStateWithLifecycle()
    val compiling by mainViewModel.compiling.collectAsStateWithLifecycle()
    val message by mainViewModel.message.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            if (currentRoute != "onboarding") {
                NavigationBar {
                    destinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy
                            ?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo("home") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { androidx.compose.material3.Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "onboarding",
            modifier = Modifier.padding(padding),
        ) {
            composable("onboarding") {
                OnboardingScreen(
                    onContinue = {
                        navController.navigate("home") { popUpTo("onboarding") { inclusive = true } }
                    },
                )
            }
            composable("home") {
                HomeScreen(
                    healthState = healthState,
                    rules = rules,
                    records = records,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onOpenRules = { navController.navigate("rules") },
                    onOpenInbox = { navController.navigate("inbox") },
                    onOpenHealth = { navController.navigate("health") },
                )
            }
            composable("rules") {
                RulesScreen(
                    rules = rules,
                    onCreateRule = { navController.navigate("rules/create") },
                    onToggleRule = mainViewModel::toggleRule,
                    onDeleteRule = mainViewModel::deleteRule,
                )
            }
            composable("rules/create") {
                RuleCreateScreen(
                    draft = draft,
                    compiling = compiling,
                    message = message,
                    onPropose = mainViewModel::proposeRule,
                    onSave = mainViewModel::saveDraft,
                    onDiscard = mainViewModel::discardDraft,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("inbox") {
                InboxScreen(
                    records = records,
                    onOpenDetail = { index -> navController.navigate("inbox/detail/$index") },
                )
            }
            composable(
                route = "inbox/detail/{index}",
                arguments = listOf(navArgument("index") { type = NavType.IntType }),
            ) { entry ->
                val index = entry.arguments?.getInt("index") ?: -1
                val record = records.getOrNull(index)
                InboxDetailScreen(
                    record = record,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("health") {
                HealthScreen(
                    healthState = healthState,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onRefresh = mainViewModel::refreshHealth,
                )
            }
            composable("settings") {
                SettingsScreen(
                    totalRecords = records.size,
                    onClearRecords = mainViewModel::clearRecords,
                )
            }
        }
    }
}
