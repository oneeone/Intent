package com.oneeone.intent

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.oneeone.intent.feature.common.IntentIcons
import com.oneeone.intent.feature.common.IntentLoadingState
import com.oneeone.intent.feature.common.PaletteFlags
import com.oneeone.intent.feature.health.HealthScreen
import com.oneeone.intent.feature.inbox.InboxDetailScreen
import com.oneeone.intent.feature.inbox.InboxScreen
import com.oneeone.intent.feature.onboarding.OnboardingScreen
import com.oneeone.intent.feature.rules.RuleCreateScreen
import com.oneeone.intent.feature.rules.RuleEditScreen
import com.oneeone.intent.feature.rules.RulesScreen
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.Rule
import com.oneeone.intent.ui.AssistantScreen
import com.oneeone.intent.ui.CorrectionScreen
import com.oneeone.intent.ui.CustomScreen
import com.oneeone.intent.ui.FeedbackScreen
import com.oneeone.intent.ui.CompletedScreen
import com.oneeone.intent.ui.ErrorScreen
import com.oneeone.intent.ui.HelpScreen
import com.oneeone.intent.ui.HomeScreen
import com.oneeone.intent.ui.IntentTheme
import com.oneeone.intent.ui.openNotificationAccessSettings
import com.oneeone.intent.ui.openNotificationPostingSettings
import com.oneeone.intent.ui.LoginScreen
import com.oneeone.intent.ui.PrivacyScreen
import com.oneeone.intent.ui.PrivacySettingsScreen
import com.oneeone.intent.ui.ProfileScreen
import com.oneeone.intent.ui.SettingsScreen
import com.oneeone.intent.ui.TourOverlay
import com.oneeone.intent.ui.TourStep
import com.oneeone.intent.system.DecisionExecutionStatus
import com.oneeone.intent.ui.UiPalette
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 主题偏好要在第一帧之前进主题状态：ViewModel 是在组合里才创建的，等它 init 再写就晚了，
        // 夜间用户每次冷启动会先按白天渲染一帧，系统栏图标也会停在深色
        val saved = getSharedPreferences("intent_user", MODE_PRIVATE)
        UiPalette.dark = saved.getBoolean("theme_dark", false)
        UiPalette.accentArgb = saved.getInt("accent_argb", 0xFF4A5BC4.toInt())
        PaletteFlags.dark = UiPalette.dark
        PaletteFlags.accentArgb = UiPalette.accentArgb
        enableEdgeToEdge()
        setContent {
            IntentTheme {
                IntentApp((application as IntentApplication).mainViewModel())
            }
        }
    }
}

private data class TopDestination(val route: String, val label: String, val icon: ImageVector)

private val topRoutes = setOf("home", "rules", "assistant", "inbox", "profile")

private val tourSteps = listOf(
    TourStep("home", "hero", "通知保护", "开启保护后，Intent 开始读取并判断通知；关闭后立即停止处理，期间不接收、也不分析任何通知。"),
    TourStep("home", "home.stats", "今日概览", "此处统计今日已保护与已收纳的通知数量；下方为规则概览，点击可进入规则页。"),
    TourStep("rules", "rules.header", "规则入口", "点击右上角「＋」，用一句话描述处理习惯，Intent 生成规则草稿，确认后生效。"),
    TourStep("rules", "rules.card", "规则卡片", "每张卡片对应一条规则，显示适用应用与处理方式；长按卡片可临时停用，右侧开关控制启用状态。"),
    TourStep("assistant", "ai.input", "对话设置", "在输入框中描述需求，例如「外卖通知不要收纳」；Intent 给出处理方案，确认后生成规则。"),
    TourStep("assistant", "ai.correct", "纠错入口", "若判断结果有误，可在此说明正确的处理方式；反馈记录可在「我的 - 纠错记录」中查看。"),
    TourStep("inbox", "inbox.filters", "通知筛选", "顶部两个入口：左边按应用筛选，中间按处理结果筛选，点开后在弹窗里选；向左滑动单条通知可标记为完成。"),
    TourStep("inbox", "inbox.add", "手动添加", "点击「＋」可手动添加一条通知，用于验证 Intent 的处理结果。"),
    TourStep("profile", "profile.custom", "用户自定义", "在 Intent 中生成的设置会在此逐条列出，仅供查看，不可修改。"),
    TourStep("profile", "profile.colorcard", "主题与色卡", "可选择白日或夜间主题；点击色卡即切换全局配色，右侧圆钮为取色盘，支持自定义颜色。"),
)

@Composable
fun IntentApp(mainViewModel: MainViewModel = viewModel()) {
    val navController = rememberNavController()
    LaunchedEffect(Unit) { mainViewModel.bootstrap() }
    val destinations = listOf(
        TopDestination("home", "首页", Icons.Filled.Home),
        TopDestination("rules", "规则", Icons.AutoMirrored.Filled.List),
        TopDestination("assistant", "AI", IntentIcons.Sparkle),
        TopDestination("inbox", "收纳箱", Icons.Filled.Notifications),
        TopDestination("profile", "我的", Icons.Filled.Person),
    )
    val anchors = remember { mutableStateMapOf<String, Rect>() }
    var tourIndex by remember { mutableStateOf(0) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route

    val healthState by mainViewModel.healthState.collectAsStateWithLifecycle()
    val rules by mainViewModel.rules.collectAsStateWithLifecycle()
    val records by mainViewModel.records.collectAsStateWithLifecycle()
    val ruleHitCounts by mainViewModel.ruleHitCounts.collectAsStateWithLifecycle()
    val handledToday by mainViewModel.todayCompletedCount.collectAsStateWithLifecycle()
    val todayRecordCount by mainViewModel.todayRecordCount.collectAsStateWithLifecycle()
    val completedTimes by mainViewModel.completedTimes.collectAsStateWithLifecycle()
    val completedToday by mainViewModel.completedRecordsToday.collectAsStateWithLifecycle()
    val draft by mainViewModel.draft.collectAsStateWithLifecycle()
    val compiling by mainViewModel.compiling.collectAsStateWithLifecycle()
    val compileFailure by mainViewModel.compileFailure.collectAsStateWithLifecycle()
    val savingDraft by mainViewModel.savingDraft.collectAsStateWithLifecycle()
    val draftSaveError by mainViewModel.draftSaveError.collectAsStateWithLifecycle()
    val onboarded by mainViewModel.onboarded.collectAsStateWithLifecycle()

    // 重看引导时从头开始；上一次走过留下的位置全部作废，等页面重新上报
    LaunchedEffect(onboarded) {
        if (!onboarded) {
            tourIndex = 0
            anchors.clear()
        }
    }

    // 每一步先等页面切过去、排好版，再让圈淡进来
    var tourSettled by remember(tourIndex, onboarded) { mutableStateOf(false) }
    LaunchedEffect(tourIndex, onboarded) {
        if (!onboarded && tourIndex in tourSteps.indices) {
            tourSettled = false
            delay(200)
            tourSettled = true
        }
    }

    // 首次引导：先切到这一页，等页面把位置报上来再画圈，避免圈叠在上一页
    LaunchedEffect(tourIndex, onboarded, currentRoute) {
        if (!onboarded && tourIndex in tourSteps.indices) {
            val step = tourSteps[tourIndex]
            if (currentRoute != step.route) {
                // 上一轮留下的位置作废，等新页面重新报
                anchors.remove(step.anchor)
                navController.navigate(step.route) {
                    popUpTo("home") { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }
    val nickname by mainViewModel.nickname.collectAsStateWithLifecycle()
    val phone by mainViewModel.phone.collectAsStateWithLifecycle()
    val avatar by mainViewModel.avatar.collectAsStateWithLifecycle()
    val avatarImagePath by mainViewModel.avatarImagePath.collectAsStateWithLifecycle()
    val cacheSizeMb by mainViewModel.cacheSizeMb.collectAsStateWithLifecycle()
    val feedbackSent by mainViewModel.feedbackSent.collectAsStateWithLifecycle()
    val correctedIds by mainViewModel.correctedIds.collectAsStateWithLifecycle()
    val chat by mainViewModel.chat.collectAsStateWithLifecycle()
    val customEntries by mainViewModel.customEntries.collectAsStateWithLifecycle()
    val accentHistory by mainViewModel.accentHistory.collectAsStateWithLifecycle()
    val aiCorrections by mainViewModel.aiCorrections.collectAsStateWithLifecycle()
    val cloudAiEnabled by mainViewModel.cloudAiEnabled.collectAsStateWithLifecycle()
    val retentionDays by mainViewModel.retentionDays.collectAsStateWithLifecycle()
    val detailRuleName by mainViewModel.detailRuleName.collectAsStateWithLifecycle()
    val dataError by mainViewModel.dataError.collectAsStateWithLifecycle()
    val executions by mainViewModel.decisionExecutions.collectAsStateWithLifecycle()
    val dataLoaded by mainViewModel.dataLoaded.collectAsStateWithLifecycle()
    val demoResetMessage by mainViewModel.demoResetMessage.collectAsStateWithLifecycle()

    // 演示数据恢复只有成败一句，用 toast 就够；弹过就清掉，转屏不重复提示
    val demoToastContext = LocalContext.current
    LaunchedEffect(demoResetMessage) {
        val message = demoResetMessage
        if (message != null) {
            Toast.makeText(demoToastContext, message, Toast.LENGTH_SHORT).show()
            mainViewModel.clearDemoResetMessage()
        }
    }

    // 读库通常几十毫秒；只有真的慢到用户会看见空列表时，才把加载态亮出来，避免闪一下
    var showDataLoading by remember { mutableStateOf(false) }
    LaunchedEffect(dataLoaded) {
        if (dataLoaded) {
            showDataLoading = false
        } else {
            delay(180)
            showDataLoading = true
        }
    }

    val uiContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mainViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) mainViewModel.refreshHealth()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
        containerColor = com.oneeone.intent.ui.BgPage,
        bottomBar = {
            if (currentRoute in topRoutes) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(com.oneeone.intent.ui.StrokeSoft),
                    )
                    Box(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            val bar = coords.boundsInRoot()
                            val count = destinations.size
                            val w = bar.width / count
                            repeat(count) { i ->
                                anchors["tab$i"] = Rect(
                                    left = bar.left + w * i,
                                    top = bar.top,
                                    right = bar.left + w * (i + 1),
                                    bottom = bar.bottom,
                                )
                            }
                        },
                    ) {
                        NavigationBar(
                            containerColor = com.oneeone.intent.ui.CardBg,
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
                                    indicatorColor = com.oneeone.intent.ui.BrandIndigo.copy(alpha = 0.12f),
                                    unselectedIconColor = com.oneeone.intent.ui.TextSecondary,
                                    unselectedTextColor = com.oneeone.intent.ui.TextSecondary,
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
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
            // 引导期间页面直接换，不做动画，免得上一页还留在画面里和圈叠在一起。
            // 平时：底部 tab 之间淡入淡出；进子页从右侧滑进来，返回原路滑回去，跟手的返回手势对得上
            enterTransition = {
                when {
                    !onboarded -> EnterTransition.None
                    initialState.destination.route in topRoutes && targetState.destination.route in topRoutes ->
                        fadeIn(tween(220))
                    else -> slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(220))
                }
            },
            exitTransition = {
                when {
                    !onboarded -> ExitTransition.None
                    initialState.destination.route in topRoutes && targetState.destination.route in topRoutes ->
                        fadeOut(tween(200))
                    else -> slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(220))
                }
            },
            popEnterTransition = {
                if (!onboarded) EnterTransition.None
                else slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(220))
            },
            popExitTransition = {
                if (!onboarded) ExitTransition.None
                else slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(220))
            },
        ) {
            composable("home") {
                HomeScreen(
                    healthState = healthState,
                    rules = rules,
                    records = records,
                    nickname = nickname,
                    handledToday = handledToday,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onOpenPermission = { openNotificationAccessSettings(uiContext) },
                    onOpenHealth = { navController.navigate("health") },
                    onOpenRules = { navController.navigate("rules") },
                    onOpenInbox = { navController.navigate("inbox") },
                    onOpenCompleted = { navController.navigate("profile/completed") },
                    onOpenRecord = { key -> navController.navigate("inbox/detail/${Uri.encode(key)}") },
                    onAnchor = { name, rect -> anchors[name] = rect },
                )
            }
            composable("assistant") {
                AssistantScreen(
                    messages = chat,
                    onSend = mainViewModel::sendChat,
                    onCreateRule = { text ->
                        prefill = text
                        mainViewModel.markDraftFromAssistant(text)
                        mainViewModel.proposeRule(text)
                        navController.navigate("rules/create") { launchSingleTop = true }
                    },
                    onOpenCorrection = { navController.navigate("profile/correction") },
                    onCorrection = mainViewModel::addAiCorrection,
                    onBack = { },
                    showBack = false,
                    // 引导第 5、6 步圈的是这一页，位置必须报上来，否则引导层不显示
                    onAnchor = { name, rect -> anchors[name] = rect },
                )
            }
            composable("rules") {
                RulesScreen(
                    rules = rules,
                    onCreateRule = { navController.navigate("rules/create") },
                    onManualCreate = { navController.navigate("rules/manual") },
                    onToggleRule = mainViewModel::toggleRule,
                    onDeleteRule = mainViewModel::deleteRule,
                    onEditRule = { rule -> navController.navigate("rules/edit/${rule.id}") },
                    hitCounts = ruleHitCounts,
                    onAnchor = { name, rect -> anchors[name] = rect },
                )
            }
            composable("rules/manual") {
                // 手动新建：先摆一条空白规则在编辑页里，保存后才真正进仓库，中途返回不留空壳
                val blank = remember {
                    Rule(
                        id = "rule-${System.currentTimeMillis()}",
                        name = "新规则",
                        action = DecisionAction.SILENCE,
                        priority = 50,
                    )
                }
                RuleEditScreen(
                    rule = blank,
                    isNew = true,
                    onSave = { created ->
                        mainViewModel.saveManualRule(created)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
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
                    saving = savingDraft,
                    errorMessage = compileFailure?.message,
                    errorRetryable = compileFailure?.retryable == true,
                    saveErrorMessage = draftSaveError,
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
                    onOpenDetail = { key -> navController.navigate("inbox/detail/${Uri.encode(key)}") },
                    onComplete = mainViewModel::completeRecord,
                    onAdd = { title, content, action, category, custom ->
                        mainViewModel.addManualRecord(title, content, action, category, custom)
                    },
                    onAnchor = { name, rect -> anchors[name] = rect },
                    completedAt = completedTimes,
                    onClearAll = mainViewModel::clearRecords,
                )
            }
            composable(
                route = "inbox/detail/{notificationKey}",
                arguments = listOf(navArgument("notificationKey") { type = NavType.StringType }),
            ) { entry ->
                val key = entry.arguments?.getString("notificationKey")
                val record = records.firstOrNull { it.envelope.notificationKey == key }
                val execution = record?.let(executions::forRecord)
                val postingPermissionUnavailable =
                    execution?.status == DecisionExecutionStatus.FAILED &&
                        execution.reason?.contains("通知发送权限不可用") == true
                // 规则可能改过名：按这条判断的发生时刻去快照里取当时那一版
                LaunchedEffect(record?.decision?.eventId) {
                    mainViewModel.loadDetailRuleName(record)
                }
                InboxDetailScreen(
                    record = record,
                    onBack = { navController.popBackStack() },
                    ruleName = detailRuleName,
                    proxyAlertStatus = when (execution?.status) {
                        DecisionExecutionStatus.PUBLISHED -> "已提交系统"
                        DecisionExecutionStatus.SKIPPED -> execution.reason ?: "无需发布"
                        DecisionExecutionStatus.UNSUPPORTED -> execution.reason ?: "当前环境不可用"
                        DecisionExecutionStatus.FAILED -> execution.reason ?: "发布失败"
                        null -> null
                    },
                    postingPermissionUnavailable = postingPermissionUnavailable,
                    postingPermissionNowGranted = healthState.notificationPostingGranted,
                    onOpenPostingSettings = { openNotificationPostingSettings(uiContext) },
                    ruleId = record?.decision?.matchedRuleId,
                    corrected = record?.let { correctedIds.contains(it.decision.eventId) } == true,
                    onCorrect = { toAction, reason, note ->
                        record?.let { mainViewModel.correctDecision(it, toAction, reason, note) }
                    },
                    onOpenRuleEdit = { id -> navController.navigate("rules/edit/$id") },
                    onCreateRule = { text ->
                        prefill = text
                        mainViewModel.proposeRule(text)
                        navController.navigate("rules/create") { launchSingleTop = true }
                    },
                )
            }
            composable("profile") {
                ProfileScreen(
                    nickname = nickname,
                    phone = phone,
                    avatar = avatar,
                    avatarImagePath = avatarImagePath,
                    ruleCount = rules.size,
                    todayNotificationCount = todayRecordCount,
                    onOpenLogin = { navController.navigate("login") },
                    onPickAvatarImage = mainViewModel::setAvatarFromGallery,
                    onChangeAvatar = mainViewModel::updateAvatar,
                    onRename = mainViewModel::rename,
                    onOpenHelp = { navController.navigate("profile/help") },
                    onOpenFeedback = { navController.navigate("profile/feedback") },
                    onOpenSettings = { navController.navigate("profile/settings") },
                    onOpenRules = { navController.navigate("rules") },
                    onOpenInbox = { navController.navigate("inbox") },
                    customCount = customEntries.size,
                    onOpenCustom = { navController.navigate("profile/custom") },
                    onAnchor = { name, rect -> anchors[name] = rect },
                    onDarkTheme = mainViewModel::setDarkTheme,
                    onAccent = mainViewModel::setAccentColor,
                    onOpenCompleted = { navController.navigate("profile/completed") },
                    onReplayTour = mainViewModel::replayOnboarding,
                    accentHistory = accentHistory,
                    onAccentCustom = mainViewModel::applyCustomAccent,
                )
            }
            composable("login") {
                val codeRequest by mainViewModel.codeRequest.collectAsState()
                val loginError by mainViewModel.loginError.collectAsState()
                // 只有云端校验通过、身份真的换成这个号码了，才退回上一页
                var submittedPhone by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(phone, submittedPhone) {
                    val target = submittedPhone
                    if (target != null && phone == target) {
                        submittedPhone = null
                        navController.popBackStack()
                    }
                }
                LoginScreen(
                    codeRequest = codeRequest,
                    loginError = loginError,
                    onRequestCode = mainViewModel::requestLoginCode,
                    onClearError = mainViewModel::clearLoginError,
                    onSubmit = { phoneNumber, code ->
                        submittedPhone = phoneNumber
                        mainViewModel.submitLoginCode(phoneNumber, code)
                    },
                    onBack = {
                        mainViewModel.clearLoginFeedback()
                        navController.popBackStack()
                    },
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
            composable("profile/custom") {
                CustomScreen(
                    entries = customEntries,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/correction") {
                CorrectionScreen(
                    records = records,
                    correctedIds = correctedIds,
                    aiCorrections = aiCorrections,
                    onMarkCorrected = mainViewModel::markCorrected,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/settings") {
                val digestEnabled by mainViewModel.dailyDigest.collectAsStateWithLifecycle()
                val digestTime by mainViewModel.rememberTime.collectAsStateWithLifecycle()
                SettingsScreen(
                    onOpenCloudConnection = if (BuildConfig.HTTP_CLOUD_ENABLED) ({
                        uiContext.startActivity(android.content.Intent().setClassName(
                            uiContext.packageName, "com.oneeone.intent.HttpConnectionActivity",
                        ))
                    }) else null,
                    digestEnabled = digestEnabled,
                    digestTime = digestTime,
                    onDigestEnabledChange = mainViewModel::setDailyDigest,
                    onDigestTimeChange = mainViewModel::setRememberTime,
                    nickname = nickname,
                    phone = phone,
                    cacheSizeMb = cacheSizeMb,
                    onClearCache = mainViewModel::clearCache,
                    // 退出后回「我的」：留在设置页会看着没反应
                    onLogout = {
                        mainViewModel.logout()
                        navController.popBackStack()
                    },
                    onOpenPrivacy = { navController.navigate("profile/privacy") },
                    onOpenPrivacySettings = { navController.navigate("profile/privacy/settings") },
                    onOpenHealth = { navController.navigate("health") },
                    onOpenCorrection = { navController.navigate("profile/correction") },
                    onRestoreDemoData = mainViewModel::restoreDemoData,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("profile/completed") {
                CompletedScreen(
                    records = completedToday,
                    onBack = { navController.popBackStack() },
                )
            }

            composable("profile/privacy") {
                PrivacyScreen(onBack = { navController.popBackStack() })
            }
            composable("profile/privacy/settings") {
                PrivacySettingsScreen(
                    cloudAiEnabled = cloudAiEnabled,
                    onCloudAiChange = mainViewModel::setCloudAi,
                    retentionDays = retentionDays,
                    onRetentionChange = mainViewModel::setRetentionDays,
                    onExport = {
                        val file = ExportBundle.write(uiContext, mainViewModel.exportJson())
                        ExportBundle.share(uiContext, file)
                        file.name
                    },
                    onClearLocalData = mainViewModel::clearLocalData,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("health") {
                HealthScreen(
                    healthState = healthState,
                    onToggleProtection = mainViewModel::toggleProtection,
                    onRefresh = mainViewModel::refreshHealth,
                    onBack = { navController.popBackStack() },
                    onOpenPermission = { openNotificationAccessSettings(uiContext) },
                    onOpenPostingSettings = { openNotificationPostingSettings(uiContext) },
                    onReconnect = mainViewModel::reconnectListener,
                )
            }
        }
    }

        // 数据层起不来时盖在最上层：讲清楚现在数据会落到哪、给「重新打开」和「先继续用」两个出口
        val shownDataError = dataError
        if (shownDataError != null) {
            ErrorScreen(
                error = shownDataError,
                onRetry = { mainViewModel.retryDataLayer() },
                onDismiss = { mainViewModel.dismissDataError() },
            )
        }

        // 主页面还在读库时先给统一的加载态，别让用户先看到「这里还没有通知」再突然冒出一列
        if (showDataLoading && !showSplash && shownDataError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(com.oneeone.intent.ui.BgPage),
                contentAlignment = Alignment.Center,
            ) {
                IntentLoadingState("正在读取本地数据…")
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
                    onContinue = { showSplash = false },
                )
            }
        }

        // 第一次打开：直接在界面上圈出来讲，不再另开一屏
        // 只有目标元素已经把位置报上来才画，页面刚切过来时宁可先空一帧，避免圈错位置
        val stepAnchor = tourSteps.getOrNull(tourIndex)?.anchor
        val tourReady = !onboarded && !showSplash && tourSettled &&
            stepAnchor != null && anchors[stepAnchor] != null
        androidx.compose.animation.AnimatedVisibility(
            visible = tourReady,
            enter = androidx.compose.animation.fadeIn(tween(180)),
            exit = androidx.compose.animation.fadeOut(tween(120)),
        ) {
            TourOverlay(
                steps = tourSteps,
                anchors = anchors,
                index = tourIndex,
                onNext = {
                    if (tourIndex == tourSteps.lastIndex) {
                        mainViewModel.completeOnboarding()
                    } else {
                        // 下一步要圈的位置先清掉，等切页后重新上报
                        anchors.remove(tourSteps[tourIndex + 1].anchor)
                        tourIndex++
                    }
                },
                onSkip = { mainViewModel.completeOnboarding() },
            )
        }
    }
}

