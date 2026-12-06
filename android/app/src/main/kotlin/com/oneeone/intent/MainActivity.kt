package com.oneeone.intent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.oneeone.intent.feature.rules.RuleEditScreen
import com.oneeone.intent.feature.rules.RulesScreen
import com.oneeone.intent.ui.CorrectionScreen
import com.oneeone.intent.ui.FeedbackScreen
import com.oneeone.intent.ui.CompletedScreen
import com.oneeone.intent.ui.DeveloperScreen
import com.oneeone.intent.ui.HelpScreen
import com.oneeone.intent.ui.HomeScreen
import com.oneeone.intent.ui.IntentTheme
import com.oneeone.intent.ui.LoginScreen
import com.oneeone.intent.ui.PrivacyScreen
import com.oneeone.intent.ui.ProfileScreen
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

private val topRoutes = setOf("home", "rules", "inbox", "profile")

@Composable
fun IntentApp(mainViewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    LaunchedEffect(Unit) { mainViewModel.bootstrap() }
    val destinations = listOf(
        TopDestination("home", "首页", Icons.Filled.Home),
        TopDestination("rules", "规则", Icons.AutoMirrored.Filled.List),
        TopDestination("inbox", "收纳箱", Icons.Filled.Notifications),
        TopDestination("profile", "我的", Icons.Filled.Person),
    )
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route

    val healthState by mainViewModel.healthState.collectAsStateWithLifecycle()
    val rules by mainViewModel.rules.collectAsStateWithLifecycle()
    val records by mainViewModel.records.collectAsStateWithLifecycle()
    val handledToday by mainViewModel.todayCompletedCount.collectAsStateWithLifecycle()
    val completedToday by mainViewModel.completedRecordsToday.collectAsStateWithLifecycle()
    val draft by mainViewModel.draft.collectAsStateWithLifecycle()
    val compiling by mainViewModel.compiling.collectAsStateWithLifecycle()
    val message by mainViewModel.message.collectAsStateWithLifecycle()
    val nickname by mainViewModel.nickname.collectAsStateWithLifecycle()
    val phone by mainViewModel.phone.collectAsStateWithLifecycle()
    val avatar by mainViewModel.avatar.collectAsStateWithLifecycle()
    val avatarImagePath by mainViewModel.avatarImagePath.collectAsStateWithLifecycle()
    val dailyDigest by mainViewModel.dailyDigest.collectAsStateWithLifecycle()
    val nightQuiet by mainViewModel.nightQuiet.collectAsStateWithLifecycle()
    val rememberTime by mainViewModel.rememberTime.collectAsStateWithLifecycle()
    val preferenceTone by mainViewModel.preferenceTone.collectAsStateWithLifecycle()
    val cacheSizeMb by mainViewModel.cacheSizeMb.collectAsStateWithLifecycle()
    val feedbackSent by mainViewModel.feedbackSent.collectAsStateWithLifecycle()
    val correctedIds by mainViewModel.correctedIds.collectAsStateWithLifecycle()

    // 仅调试：收到调试广播里的文字后，直接带进新建规则页（release 包不会注册这个广播）
    val debugText by DebugInput.text.collectAsState()
    var prefill by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(debugText) {
        val incoming = debugText
        if (!incoming.isNullOrBlank()) {
            prefill = incoming
            navController.navigate("rules/create") { launchSingleTop = true }
            DebugInput.text.value = null
        }
    }

    // 每次打开都盖一层启动画面：c 转一圈后整层淡出，首页淡进来
    var showSplash by remember { mutableStateOf(true) }
    val splashAlpha by animateFloatAsState(
        targetValue = if (showSplash) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "splashAlpha",
    )

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = {
            if (currentRoute in topRoutes) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFFEBEDF5)),
                    )
                    NavigationBar(
                        containerColor = Color.White,
                        tonalElevation = 0.dp,
                    ) {
                        destinations.forEach { destination ->
                            val selected = currentDestination?.hierarchy
                                ?.any { it.route == destination.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    // 已经在这个 tab 上就不再跳转，避免页面反复重建
                                    if (currentRoute == destination.route) return@NavigationBarItem
                                    navController.navigate(destination.route) {
                                        popUpTo("home") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = com.oneeone.intent.ui.BrandIndigo,
                                    selectedTextColor = com.oneeone.intent.ui.BrandIndigo,
                                    indicatorColor = com.oneeone.intent.ui.BrandIndigo.copy(alpha = 0.10f),
                                    unselectedIconColor = Color(0xFF7A8098),
                                    unselectedTextColor = Color(0xFF7A8098),
                                ),
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = {
                                    Text(
                                        text = destination.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                            )
                        }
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
            composable("home") {
                HomeScreen(
                    healthState = healthState,
                    rules = rules,
                    records = records,
                    nickname = nickname,
                    handledToday = handledToday,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onOpenRules = { navController.navigate("rules") },
                    onOpenInbox = { navController.navigate("inbox") },
                    onOpenRecord = { index -> navController.navigate("inbox/detail/$index") },
                )
            }
            composable("rules") {
                RulesScreen(
                    rules = rules,
                    onCreateRule = { navController.navigate("rules/create") },
                    onToggleRule = mainViewModel::toggleRule,
                    onDeleteRule = mainViewModel::deleteRule,
                    onEditRule = { rule -> navController.navigate("rules/edit/${rule.id}") },
                )
            }
            composable(
                route = "rules/edit/{ruleId}",
                arguments = listOf(navArgument("ruleId") { type = NavType.StringType }),
            ) { entry ->
                val ruleId = entry.arguments?.getString("ruleId")
                RuleEditScreen(
                    rule = rules.firstOrNull { it.id == ruleId },
                    onSave = { updated ->
                        mainViewModel.updateRule(updated)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("rules/create") {
                RuleCreateScreen(
                    draft = draft,
                    compiling = compiling,
                    message = message,
                    prefill = prefill,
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
                    onComplete = mainViewModel::completeRecord,
                    onAdd = { title, content, action, category, custom ->
                        mainViewModel.addManualRecord(title, content, action, category, custom)
                    },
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
            composable("profile") {
                ProfileScreen(
                    nickname = nickname,
                    phone = phone,
                    avatar = avatar,
                    avatarImagePath = avatarImagePath,
                    dailyDigest = dailyDigest,
                    nightQuiet = nightQuiet,
                    ruleCount = rules.size,
                    handledCount = handledToday,
                    onToggleDailyDigest = mainViewModel::setDailyDigest,
                    onToggleNightQuiet = mainViewModel::setNightQuiet,
                    onOpenLogin = { navController.navigate("login") },
                    onPickAvatarImage = mainViewModel::setAvatarFromGallery,
                    onChangeAvatar = mainViewModel::updateAvatar,
                    onRename = mainViewModel::rename,
                    onOpenHelp = { navController.navigate("profile/help") },
                    onOpenFeedback = { navController.navigate("profile/feedback") },
                    onOpenSettings = { navController.navigate("profile/settings") },
                    onOpenRules = { navController.navigate("rules") },
                    onOpenCompleted = { navController.navigate("profile/completed") },
                )
            }
            composable("login") {
                LoginScreen(
                    onSubmit = { phoneNumber ->
                        mainViewModel.loginWithPhone(phoneNumber)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                    onOpenPrivacy = { navController.navigate("profile/privacy") },
                )
            }
            composable("profile/help") {
                HelpScreen(onBack = { navController.popBackStack() })
            }
            composable("profile/feedback") {
                FeedbackScreen(
                    sent = feedbackSent,
                    onSend = mainViewModel::sendFeedback,
                    onReset = mainViewModel::resetFeedbackState,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/correction") {
                CorrectionScreen(
                    records = records,
                    correctedIds = correctedIds,
                    onMarkCorrected = mainViewModel::markCorrected,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/settings") {
                SettingsScreen(
                    nickname = nickname,
                    cacheSizeMb = cacheSizeMb,
                    onClearCache = mainViewModel::clearCache,
                    onLogout = mainViewModel::logout,
                    onOpenPrivacy = { navController.navigate("profile/privacy") },
                    onOpenHealth = { navController.navigate("health") },
                    onOpenCorrection = { navController.navigate("profile/correction") },
                    onOpenDeveloper = { navController.navigate("profile/developer") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/completed") {
                CompletedScreen(
                    records = completedToday,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/developer") {
                DeveloperScreen(
                    rememberTime = rememberTime,
                    preferenceTone = preferenceTone,
                    onSetRememberTime = mainViewModel::setRememberTime,
                    onSetPreferenceTone = mainViewModel::setPreferenceTone,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/privacy") {
                PrivacyScreen(onBack = { navController.popBackStack() })
            }
            composable("health") {
                HealthScreen(
                    healthState = healthState,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onRefresh = mainViewModel::refreshHealth,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }

        // 启动画面叠在最上层，转完一圈后整层淡出，首页随之淡入
        if (showSplash || splashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = splashAlpha },
            ) {
                OnboardingScreen(
                    onContinue = {
                        mainViewModel.completeOnboarding()
                        showSplash = false
                    },
                )
            }
        }
    }
}

