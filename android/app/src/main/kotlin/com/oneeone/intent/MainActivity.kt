package com.oneeone.intent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oneeone.intent.feature.health.HealthScreen
import com.oneeone.intent.feature.inbox.InboxScreen
import com.oneeone.intent.feature.onboarding.OnboardingScreen
import com.oneeone.intent.feature.rules.RulesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                IntentApp()
            }
        }
    }
}

private data class TopDestination(val route: String, val label: String)

@Composable
fun IntentApp(mainViewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    val destinations = listOf(
        TopDestination("health", "状态"),
        TopDestination("rules", "规则"),
        TopDestination("inbox", "收纳箱"),
    )
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val healthState by mainViewModel.healthState.collectAsStateWithLifecycle()
    val rules by mainViewModel.rules.collectAsStateWithLifecycle()
    val records by mainViewModel.records.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            if (currentDestination?.route != "onboarding") {
                NavigationBar {
                    destinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo("health") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Text(destination.label.take(1)) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController = navController, startDestination = "onboarding", modifier = Modifier.padding(padding)) {
            composable("onboarding") {
                OnboardingScreen(onContinue = {
                    navController.navigate("health") { popUpTo("onboarding") { inclusive = true } }
                })
            }
            composable("health") {
                HealthScreen(healthState = healthState, onToggleProtection = mainViewModel::toggleProtection)
            }
            composable("rules") {
                RulesScreen(rules = rules, onAddSampleRule = mainViewModel::addSampleRule)
            }
            composable("inbox") {
                InboxScreen(records = records)
            }
        }
    }
}
