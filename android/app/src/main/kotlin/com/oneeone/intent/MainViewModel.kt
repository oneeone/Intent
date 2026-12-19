package com.oneeone.intent

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.InMemoryRuleRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.decision.LocalDecisionService
import com.oneeone.intent.feature.inbox.CorrectionReason
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.feature.common.LocalDay
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.feature.common.PaletteFlags
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import com.oneeone.intent.notification.NotificationAccessController
import com.oneeone.intent.notification.FakeNotificationScenario
import com.oneeone.intent.notification.FakeNotificationSource
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.notification.NotificationProtectionPreference
import com.oneeone.intent.processing.IngressProcessingResult
import com.oneeone.intent.processing.NotificationIngressProcessor
import com.oneeone.intent.safety.RiskGuard
import com.oneeone.intent.system.AndroidPlatformCapability
import com.oneeone.intent.system.CapabilityResult
import com.oneeone.intent.system.DecisionActionExecutor
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.SystemDiagnostics
import com.oneeone.intent.system.SystemDiagnosticsReport
import com.oneeone.intent.ui.DefaultAccentHistory
import com.oneeone.intent.ui.UiPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/** 一天的毫秒数，保留周期按自然天算。 */
private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/** PRD 8 定的默认保留周期：5 天。 */
const val DefaultRetentionDays = 5

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("intent_user", Context.MODE_PRIVATE)

    private val platformCapability = AndroidPlatformCapability(app)
    private val notificationAccess = NotificationAccessController(app)
    private val notificationProtection = NotificationProtectionPreference(app)
    private val localDecisionService = LocalDecisionService()
    private val decisionActionExecutor = DecisionActionExecutor(platformCapability)
    private val riskGuard = RiskGuard()
    private val cloudGateway = MockCloudGateway()

    private val seedRules = listOf(
        Rule(
            id = "seed-family",
            name = "家人消息必达",
            categories = setOf(NotificationCategory.HUMAN_MESSAGE),
            action = DecisionAction.PROTECT,
            priority = 90,
        ),
        Rule(
            id = "seed-logistics",
            name = "物流进度提醒",
            categories = setOf(NotificationCategory.LOGISTICS),
            action = DecisionAction.ALERT,
            priority = 60,
        ),
        Rule(
            id = "seed-promotion",
            name = "促销通知安静收纳",
            categories = setOf(NotificationCategory.PROMOTION),
            keywords = setOf("优惠", "促销"),
            action = DecisionAction.ARCHIVE,
            priority = 40,
        ),
    )

    private val notificationRepository = InMemoryNotificationRepository(initial = buildInitialRecords())
    private val ruleRepository = InMemoryRuleRepository(initial = seedRules)
    private val notificationIngressProcessor by lazy(LazyThreadSafetyMode.NONE) {
        NotificationIngressProcessor(
            notificationRepository = notificationRepository,
            rulesProvider = { ruleRepository.observeRules().first() },
            decide = localDecisionService::decide,
        )
    }

    private val _draft = MutableStateFlow<RuleDraft?>(null)
    val draft = _draft.asStateFlow()

    private val _compiling = MutableStateFlow(false)
    val compiling = _compiling.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _decisionExecutions = MutableStateFlow<Map<String, DecisionExecutionResult>>(emptyMap())
    val decisionExecutions = _decisionExecutions.asStateFlow()

    /** 登录态：null 表示未登录。仅本地演示，不接入真实账号体系。 */
    private val _nickname = MutableStateFlow(prefs.getString("nickname", null))
    val nickname = _nickname.asStateFlow()

    /** 登录手机号，null 表示未登录。 */
    private val _phone = MutableStateFlow(prefs.getString("phone", null))
    val phone = _phone.asStateFlow()

    /** 头像样式下标，对应 ui/Avatars.kt 里的预设。 */
    private val _avatar = MutableStateFlow(prefs.getInt("avatar", 0))
    val avatar = _avatar.asStateFlow()

    /** 用户从相册选的本人照片，为空时用预设头像。 */
    private val _avatarImagePath = MutableStateFlow(prefs.getString("avatar_path", null))
    val avatarImagePath = _avatarImagePath.asStateFlow()

    private val _lowDisturb = MutableStateFlow(prefs.getBoolean("low_disturb", true))
    val lowDisturb = _lowDisturb.asStateFlow()

    /** 每日汇总：把当天收纳的通知定时汇总成一条。 */
    private val _dailyDigest = MutableStateFlow(prefs.getBoolean("daily_digest", true))
    val dailyDigest = _dailyDigest.asStateFlow()

    private val _nightQuiet = MutableStateFlow(prefs.getBoolean("night_quiet", true))
    val nightQuiet = _nightQuiet.asStateFlow()

    /** 每天几点提醒（开发者模式里自己设）。 */
    private val _rememberTime = MutableStateFlow(prefs.getString("remember_time", "08:00") ?: "08:00")
    val rememberTime = _rememberTime.asStateFlow()

    /** 消息倾向：important 只看重要的 / balanced 均衡 / all 尽量都提醒。 */
    private val _preferenceTone = MutableStateFlow(prefs.getString("preference_tone", "balanced") ?: "balanced")
    val preferenceTone = _preferenceTone.asStateFlow()

    private val _cacheSizeMb = MutableStateFlow(prefs.getFloat("cache_mb", 12.6f))
    val cacheSizeMb = _cacheSizeMb.asStateFlow()

    private val _feedbackSent = MutableStateFlow(false)
    val feedbackSent = _feedbackSent.asStateFlow()

    private val _correctedIds = MutableStateFlow(
        prefs.getStringSet("corrected_ids", emptySet())?.toSet() ?: emptySet(),
    )
    val correctedIds = _correctedIds.asStateFlow()

    /** 是否已经看过首次引导，看过之后不再出现。 */
    private val _onboarded = MutableStateFlow(prefs.getBoolean("onboarded", false))
    val onboarded = _onboarded.asStateFlow()

    fun completeOnboarding() {
        _onboarded.value = true
        prefs.edit().putBoolean("onboarded", true).apply()
    }

    /** 从头再看一遍新手引导。 */
    fun replayOnboarding() {
        _onboarded.value = false
        prefs.edit().putBoolean("onboarded", false).apply()
    }
    /** 冷启动时把上次用的那个身份的数据装回来。 */
    private var bootstrapped = false

    fun bootstrap() {
        if (bootstrapped) return
        bootstrapped = true
        val savedIdentity = prefs.getString("identity", null) ?: "guest"
        val savedPhone = prefs.getString("phone", null)
        val restoringIdentity = if (savedIdentity == "guest") {
            _phone.value = null
            restoreGuestProfile()
            // 未登录身份也要把上次的记录和规则装回来，否则冷启动会退回样例数据
            loadIdentity("guest")
        } else {
            _phone.value = savedPhone ?: savedIdentity
            val restore = loadIdentity(savedIdentity)
            restoreProfile(savedIdentity)
            prefs.edit().putString("phone", _phone.value ?: savedIdentity).apply()
            restore
        }
        viewModelScope.launch {
            // Restore stored notification keys before consuming queued system callbacks.
            restoringIdentity.join()
            NotificationEventBus.events.collect { envelope ->
                refreshNotificationHealth()
                val health = platformCapability.healthState.value
                if (!platformCapability.protectionEnabled.value ||
                    !health.notificationAccessGranted || !health.listenerConnected ||
                    !notificationProtection.accepts(envelope.postedAtEpochMillis)
                ) return@collect

                val owner = identity
                try {
                    val result = notificationIngressProcessor.process(envelope)
                    if (result !is IngressProcessingResult.Processed || owner != identity) return@collect
                    persistIncomingRecords()
                    val execution = decisionActionExecutor.execute(result.record.decision)
                    val recordStillExists = notificationRepository.getByEventId(execution.eventId) != null
                    if (owner == identity && recordStillExists) {
                        _decisionExecutions.value += (execution.eventId to execution)
                        persistIncomingRecords()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    _message.value = error.message?.let { "通知处理失败：$it" } ?: "通知处理失败，请稍后重试"
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            NotificationEventBus.connectionState.collect { refreshNotificationHealth() }
        }
        viewModelScope.launch {
            notificationAccess.observeAccessChanges().collect { refreshNotificationHealth() }
        }
        // 主题偏好：白天/夜间 + 主色，进应用即生效
        UiPalette.dark = prefs.getBoolean("theme_dark", false)
        UiPalette.accentArgb = prefs.getInt("accent_argb", 0xFF4A5BC4.toInt())
        PaletteFlags.dark = UiPalette.dark
        PaletteFlags.accentArgb = UiPalette.accentArgb
    }

    /** 白天 / 夜间切换，直接落在主题状态上并记住。 */
    fun setDarkTheme(dark: Boolean) {
        UiPalette.dark = dark
        PaletteFlags.dark = dark
        prefs.edit().putBoolean("theme_dark", dark).apply()
    }

    /** 换主色：预设色卡和取色盘都走这一个入口，整站跟着变。 */
    fun setAccentColor(argb: Int) {
        UiPalette.accentArgb = argb
        PaletteFlags.accentArgb = argb
        prefs.edit().putInt("accent_argb", argb).apply()
    }

    /** 色卡里最近用过的 5 个颜色，取色盘确认后新的进末尾、最旧的被挤掉。 */
    private val _accentHistory = MutableStateFlow(loadAccentHistory())
    val accentHistory = _accentHistory.asStateFlow()

    private fun loadAccentHistory(): List<Int> {
        val raw = prefs.getString("accent_history", null)
        val saved = raw?.split(",")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
        val base = if (saved.size >= 5) saved.takeLast(5) else (saved + DefaultAccentHistory).distinct().take(5)
        val now = prefs.getInt("accent_argb", base.firstOrNull() ?: DefaultAccentHistory.first())
        return if (now in base) base else (base + now).takeLast(5)
    }

    /** 取色盘里自己调的颜色：先应用，再进色卡队列（丢掉最旧的一个）。 */
    fun applyCustomAccent(argb: Int) {
        setAccentColor(argb)
        val next = (_accentHistory.value.filter { it != argb } + argb).takeLast(5)
        _accentHistory.value = next
        prefs.edit().putString("accent_history", next.joinToString(",")).apply()
    }

    val healthState = platformCapability.healthState

    val rules = ruleRepository.observeRules()
        .stateIn(viewModelScope, SharingStarted.Eagerly, seedRules)

    /** 当前身份：手机号，未登录时是 guest。每个身份各存一套记录、规则和完成状态。 */
    private var identity: String = prefs.getString("identity", null) ?: "guest"

    // 收纳箱里左滑标记完成的记录：通知键 -> 完成时间
    private val completedAt = MutableStateFlow(LocalStore.decodeCompleted(prefs.getString("store_${identity}_completed", null)))

    /** 用户对判断的纠正，按账号各存一份；字段对齐 IF-08 的 CorrectionEvent。 */
    private val _corrections = MutableStateFlow(
        LocalStore.decodeCorrections(prefs.getString("store_${identity}_corrections", null)),
    )
    val corrections = _corrections.asStateFlow()

    /** 云端 AI 分类开关，默认关闭；关着的时候疑难通知只在本机判，不上传正文。 */
    private val _cloudAiEnabled = MutableStateFlow(prefs.getBoolean("cloud_ai", false))
    val cloudAiEnabled = _cloudAiEnabled.asStateFlow()

    /** 通知保留天数，默认 5 天（PRD 8）；0 表示不自动清理。 */
    private val _retentionDays = MutableStateFlow(prefs.getInt("retention_days", DefaultRetentionDays))
    val retentionDays = _retentionDays.asStateFlow()

    private val rawRecords = notificationRepository.observeRecords()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 列表按规则优先级从高到低排，同优先级再看时间（新的在前）
    val records = combine(
        rawRecords,
        ruleRepository.observeRules(),
        completedAt,
        _retentionDays,
    ) { list, ruleList, done, days ->
        val priorityByRule = ruleList.associate { it.id to it.priority }
        val cutoff = if (days > 0) System.currentTimeMillis() - days * DAY_MILLIS else Long.MIN_VALUE
        list.filterNot { done.containsKey(it.envelope.notificationKey) }
            .filter { days <= 0 || it.envelope.postedAtEpochMillis >= cutoff }
            .sortedWith(
                compareByDescending<NotificationRecord> { record ->
                    priorityByRule[record.decision.matchedRuleId] ?: defaultPriority(record.decision.action)
                }.thenByDescending { it.envelope.postedAtEpochMillis },
            )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 已完成通知的完成时间，按 notificationKey 索引；收纳箱按日期统计「已处理」用。 */
    val completedTimes = completedAt.asStateFlow()

    /** 自然日心跳：跨过零点后重新计数，昨天的记录不会算进今天。 */
    private val dayBoundaryTick = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

    /** 今天进入收纳箱的条数：今天进来的 + 今天处理掉的，与收纳箱「今天」那一段的口径一致。 */
    val todayRecordCount = combine(rawRecords, completedAt, dayBoundaryTick) { list, done, now ->
        val incoming = list.count { isSameDay(it.envelope.postedAtEpochMillis, now) }
        val handled = done.values.count { isSameDay(it, now) }
        incoming + handled
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** 今天左滑处理掉的条数。 */
    val todayCompletedCount = completedAt
        .map { done ->
            val now = System.currentTimeMillis()
            done.values.count { isSameDay(it, now) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** 今天左滑完成的那些通知，最新的在前。 */
    val completedRecordsToday = combine(rawRecords, completedAt) { list, done ->
        val now = System.currentTimeMillis()
        list.filter { record ->
            val at = done[record.envelope.notificationKey] ?: return@filter false
            isSameDay(at, now)
        }.sortedByDescending { done[it.envelope.notificationKey] ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun completeRecord(record: NotificationRecord) {
        completedAt.value = completedAt.value + (record.envelope.notificationKey to System.currentTimeMillis())
        persistIdentity()
    }

    private fun isSameDay(a: Long, b: Long): Boolean = LocalDay.isSameDay(a, b)

    /** 每条规则被命中的次数，规则列表展示用。数据在客户端按 matchedRuleId 统计，不额外要求数据层加字段。 */
    val ruleHitCounts = rawRecords
        .map { list ->
            list.mapNotNull { it.decision.matchedRuleId }
                .groupingBy { it }
                .eachCount()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())


    private fun defaultPriority(action: DecisionAction): Int = when (action) {
        DecisionAction.PROTECT -> 90
        DecisionAction.ALERT -> 70
        DecisionAction.SILENCE -> 40
        DecisionAction.ARCHIVE -> 40
        DecisionAction.DEFER -> 30
    }

    fun toggleProtection() {
        viewModelScope.launch {
            refreshNotificationHealth()
            val enabled = !platformCapability.protectionEnabled.value
            if (!enabled) NotificationEventBus.discardPending()
            when (val result = platformCapability.setProtectionEnabled(enabled)) {
                CapabilityResult.Success -> Unit
                is CapabilityResult.Failure -> _message.value = result.reason
                is CapabilityResult.Unsupported -> _message.value = result.reason
            }
        }
    }

    fun refreshHealth() {
        viewModelScope.launch {
            refreshNotificationHealth()
            val health = platformCapability.healthState.value
            if (platformCapability.protectionEnabled.value &&
                health.notificationAccessGranted && !health.listenerConnected
            ) {
                try {
                    notificationAccess.requestReconnect()
                } catch (_: SecurityException) {
                    // Permission can be revoked between the probe and the rebind request.
                    refreshNotificationHealth()
                }
            }
        }
    }

    fun diagnosticsSnapshot(): SystemDiagnosticsReport = SystemDiagnostics.capture(
        healthState = platformCapability.healthState.value,
        protectionEnabled = platformCapability.protectionEnabled.value,
    )

    fun reconnectNotificationListener() {
        viewModelScope.launch {
            refreshNotificationHealth()
            val health = platformCapability.healthState.value
            if (!health.notificationAccessGranted) {
                _message.value = "请先授予通知访问权限"
            } else if (!health.listenerConnected) {
                _message.value = try {
                    notificationAccess.requestReconnect()
                    "已请求系统重连，等待监听服务连接"
                } catch (_: SecurityException) {
                    "系统未接受重连请求，请检查通知访问权限"
                }
            }
        }
    }

    private suspend fun refreshNotificationHealth() {
        platformCapability.refreshHealth()
        if (!platformCapability.protectionEnabled.value) NotificationEventBus.discardPending()
    }

    fun proposeRule(text: String) {
        if (text.isBlank()) {
            _message.value = "先描述一下你希望怎么处理通知"
            return
        }
        viewModelScope.launch {
            _compiling.value = true
            when (val result = cloudGateway.compileRule(text)) {
                is CloudResult.Success -> {
                    // 从 AI 页来的草稿，名字先用用户原话，确认页还能改
                    _draft.value = if (draftFromAssistant) {
                        result.value.copy(name = text.trim().take(14))
                    } else {
                        result.value
                    }
                    _message.value = null
                }
                is CloudResult.Failure -> _message.value = "草稿生成失败：${result.code}"
            }
            _compiling.value = false
        }
    }

    fun discardDraft() {
        _draft.value = null
        draftFromAssistant = false
    }

    fun saveDraft(draft: RuleDraft) {
        val newId = "rule-${System.currentTimeMillis()}"
        if (draftFromAssistant) {
            draftFromAssistant = false
            addCustomEntry(
                CustomEntry(
                    id = newId,
                    title = pendingTitle.ifBlank { draft.name },
                    detail = pendingDetail,
                    at = nowText(),
                ),
            )
        }
        viewModelScope.launch {
            ruleRepository.save(
                Rule(
                    id = newId,
                    name = draft.name,
                    enabled = true,
                    packageNames = draft.packageNames,
                    keywords = draft.keywords,
                    categories = draft.categories,
                    action = draft.action,
                    priority = draft.priority,
                    version = 1,
                    timeWindow = draft.timeWindow,
                    exceptions = draft.exceptions,
                ),
            )
            _draft.value = null
            persistIdentity()
        }
    }

    /** AI 页的聊天记录，切页面不丢 */
    private val _chat = MutableStateFlow(
        listOf(
            ChatMessage(
                id = 0L,
                fromUser = false,
                text = "我是 Intent，有什么需要帮助吗？",
            ),
        ),
    )
    val chat = _chat.asStateFlow()

    private var draftFromAssistant = false
    private var pendingTitle = ""
    private var pendingDetail = ""

    /** 从 Intent 页确认一条设置时带上原话，设置好之后记进「用户自定义」 */
    fun markDraftFromAssistant(text: String) {
        draftFromAssistant = true
        pendingTitle = text.trim().take(24)
        pendingDetail = understanding(text)
    }

    /** 跟 Intent 聊完天、真正生效的设置，都记在这里，集中放在「我的 › 用户自定义」 */
    private val _customEntries = MutableStateFlow(loadCustomEntries())
    val customEntries = _customEntries.asStateFlow()

    /** Intent 页面的纠错，统一进总纠错 */
    private val _aiCorrections = MutableStateFlow(
        prefs.getStringSet("ai_corrections", emptySet())?.sorted().orEmpty(),
    )
    val aiCorrections = _aiCorrections.asStateFlow()

    fun addAiCorrection(text: String) {
        val content = text.trim()
        if (content.isBlank()) return
        val next = (_aiCorrections.value + content).distinct()
        _aiCorrections.value = next
        prefs.edit().putStringSet("ai_corrections", next.toSet()).apply()
    }

    private fun loadCustomEntries(): List<CustomEntry> {
        val raw = prefs.getString("custom_entries", null) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { index ->
                val item = arr.getJSONObject(index)
                CustomEntry(
                    id = item.getString("id"),
                    title = item.getString("title"),
                    detail = item.optString("detail"),
                    at = item.optString("at"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun persistCustomEntries(items: List<CustomEntry>) {
        val arr = org.json.JSONArray()
        items.forEach { item ->
            arr.put(
                org.json.JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("detail", item.detail)
                    .put("at", item.at),
            )
        }
        prefs.edit().putString("custom_entries", arr.toString()).apply()
    }

    private fun addCustomEntry(entry: CustomEntry) {
        val next = listOf(entry) + _customEntries.value
        _customEntries.value = next
        persistCustomEntries(next)
    }

    fun sendChat(text: String) {
        val content = text.trim()
        if (content.isBlank()) return
        val base = (_chat.value.maxOfOrNull { it.id } ?: 0L) + 2
        _chat.value = _chat.value + listOf(
            ChatMessage(id = base, fromUser = true, text = content),
            ChatMessage(id = base + 1, fromUser = false, text = chatReply(content), ruleText = content),
        )
    }

    private fun understanding(text: String): String {
        val target = when {
            text.contains("快递") || text.contains("包裹") || text.contains("物流") -> "快递、物流这类通知"
            text.contains("验证码") || text.contains("银行") || text.contains("支付") -> "验证码、银行这类通知"
            text.contains("广告") || text.contains("促销") || text.contains("外卖") -> "促销、广告这类通知"
            text.contains("家人") || text.contains("消息") || text.contains("聊天") -> "家人朋友发来的消息"
            else -> "你说的这类通知"
        }
        val action = when {
            text.contains("收") || text.contains("安静") || text.contains("别打扰") -> "先收进收纳箱，不响也不弹"
            text.contains("留") || text.contains("晚上") || text.contains("汇总") -> "正常收下，晚上一起提醒你"
            text.contains("立刻") || text.contains("马上") || text.contains("必须") -> "一进来就响，优先级放到最高"
            text.contains("保护") || text.contains("不能漏") -> "保护起来，提醒你亲自看"
            text.contains("关") || text.contains("不要") || text.contains("删") -> "关掉，不再打扰你"
            else -> "按你说的方式处理"
        }
        return "$target，$action"
    }

    private fun chatReply(text: String): String {
        return "明白了：${understanding(text)}。\n要我就这么设置吗？设置完会记在「我的 › 用户自定义」里。"
    }

    private fun nowText(): String =
        java.text.SimpleDateFormat("MM月dd日 HH:mm", java.util.Locale.CHINA).format(java.util.Date())

    fun toggleRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(enabled = !rule.enabled))
            persistIdentity()
        }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            ruleRepository.delete(id)
            persistIdentity()
        }
    }

    fun updateRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(version = rule.version + 1))
            persistIdentity()
        }
    }

    /** 手动填完一条规则直接保存启用，不经过 Intent，也不进「用户自定义」。 */
    fun saveManualRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(version = 1, enabled = true))
            persistIdentity()
        }
    }

    fun simulateIncoming(scenario: FakeNotificationScenario = FakeNotificationScenario.OTP) {
        viewModelScope.launch {
            val envelope = FakeNotificationSource.create(
                scenario = scenario,
                sequence = System.currentTimeMillis() % 100_000,
            )
            val decision = localDecisionService.decide(envelope, rules.value)
            notificationRepository.save(NotificationRecord(envelope, decision))
        }
    }

    /** 手动往收纳箱里加一条通知：[action] 由用户直接指定，仍过一遍安全兜底。 */
    fun addManualRecord(
        title: String,
        content: String,
        action: DecisionAction = DecisionAction.ARCHIVE,
        category: NotificationCategory = NotificationCategory.UNKNOWN,
        customWord: String? = null,
    ) {
        val trimmedTitle = title.trim().ifBlank { "手动添加的通知" }
        val trimmedContent = content.trim()
        val word = customWord?.trim()?.takeIf { it.isNotEmpty() }
        // 自己写了一个词：卡片上就显示这个词，落库仍按收纳算
        val finalAction = if (word != null) DecisionAction.ARCHIVE else action
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val key = "manual-$now"
            val envelope = NotificationEnvelope(
                eventId = key,
                notificationKey = key,
                packageName = "com.oneeone.intent.manual",
                postedAtEpochMillis = now,
                title = trimmedTitle,
                content = trimmedContent,
                categoryHint = category,
            )
            val manual = DecisionResult(
                eventId = key,
                action = finalAction,
                source = DecisionSource.LOCAL_RULE,
                risk = RiskLevel.LOW,
                confidence = ConfidenceLevel.HIGH,
                reasonCode = if (word != null) "MANUAL:$word" else "MANUAL_ADD",
                matchedRuleId = null,
                decidedAtEpochMillis = now,
            )
            val decision = riskGuard.apply(envelope, manual)
            notificationRepository.save(NotificationRecord(envelope, decision))
        }
    }

    /** 清空收纳箱：通知和已处理记录一起删掉，并把这次清空写进存储，免得下次启动又把示例数据装回来。 */
    fun clearRecords() {
        viewModelScope.launch {
            notificationRepository.clear()
            _decisionExecutions.value = emptyMap()
            completedAt.value = emptyMap()
            prefs.edit()
                .putString(storeKey("records"), LocalStore.encodeRecords(emptyList()))
                .putString(storeKey("completed"), LocalStore.encodeCompleted(emptyMap()))
                .putBoolean(storeKey("cleared"), true)
                .apply()
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    /** 云端 AI 分类开关：关掉之后疑难通知只在本机判，正文不离开设备。 */
    fun setCloudAi(enabled: Boolean) {
        _cloudAiEnabled.value = enabled
        prefs.edit().putBoolean("cloud_ai", enabled).apply()
    }

    /** 保留周期：1/5/30 天或 0（不自动清理）。超过周期的通知不再出现在收纳箱。 */
    fun setRetentionDays(days: Int) {
        _retentionDays.value = days
        prefs.edit().putInt("retention_days", days).apply()
    }

    /** 导出用的整包 JSON：规则、判断记录和纠错记录各一段。 */
    fun exportJson(): String = ExportBundle.json(
        rules = rules.value,
        records = rawRecords.value,
        corrections = _corrections.value,
        cloudAiEnabled = _cloudAiEnabled.value,
        retentionDays = _retentionDays.value,
    )

    /**
     * 隐私设置里的「清除本机数据」：历史、处理结果和纠错记录按说明删除。
     * 规则和账号留着，用户不用重建一套配置；收纳箱那次清空的口径不同，只清历史。
     */
    fun clearLocalData() {
        viewModelScope.launch {
            notificationRepository.clear()
            _decisionExecutions.value = emptyMap()
            completedAt.value = emptyMap()
            _corrections.value = emptyList()
            prefs.edit()
                .putString(storeKey("records"), LocalStore.encodeRecords(emptyList()))
                .putString(storeKey("completed"), LocalStore.encodeCompleted(emptyMap()))
                .putString(storeKey("corrections"), LocalStore.encodeCorrections(emptyList()))
                .putBoolean(storeKey("cleared"), true)
                .putStringSet("ai_corrections", emptySet())
                .putStringSet("corrected_ids", emptySet())
                .apply()
        }
    }

    fun login(name: String) {
        val value = name.trim().ifBlank { "Intent 用户" }
        _nickname.value = value
        prefs.edit().putString("nickname", value).apply()
    }

    /** 手机号 + 验证码登录（验证码在本地校验，不联网）。每个手机号各有一套自己的数据。 */
    fun loginWithPhone(phoneNumber: String) {
        val normalized = phoneNumber.trim()
        if (normalized.isEmpty()) return
        if (identity == normalized) {
            _phone.value = normalized
            prefs.edit().putString("phone", normalized).apply()
            return
        }
        // 换身份前先把现在这份存进它自己的格子
        persistIdentity()
        persistProfile()
        loadIdentity(normalized)
        restoreProfile(normalized)
        _phone.value = normalized
        prefs.edit().putString("phone", normalized).apply()
    }

    private fun storeKey(field: String, id: String = identity): String = "store_${id}_$field"

    /** 把当前身份下的记录、规则、完成状态写进它自己的存储格。 */
    private fun persistIdentity() {
        prefs.edit()
            .putString(storeKey("records"), LocalStore.encodeRecords(rawRecords.value, decisionExecutions.value))
            .putString(storeKey("rules"), LocalStore.encodeRules(rules.value))
            .putString(storeKey("completed"), LocalStore.encodeCompleted(completedAt.value))
            .putString(storeKey("corrections"), LocalStore.encodeCorrections(_corrections.value))
            .apply()
    }

    /** 直接读取仓储快照，避免界面状态流尚未收到刚保存的记录。 */
    private suspend fun persistIncomingRecords() {
        val latest = notificationRepository.observeRecords().first()
        prefs.edit()
            .putString(storeKey("records"), LocalStore.encodeRecords(latest, decisionExecutions.value))
            .putBoolean(storeKey("cleared"), false)
            .apply()
    }

    /** 切换到某个身份：把它的记录和规则装进内存，别的账号看不到。 */
    private fun loadIdentity(id: String): Job {
        val recordsJson = prefs.getString(storeKey("records", id), null)
        val rulesJson = prefs.getString(storeKey("rules", id), null)
        val completedJson = prefs.getString(storeKey("completed", id), null)

        identity = id
        prefs.edit().putString("identity", id).apply()

        val restoredRecords = recordsJson?.let(LocalStore::decodeRecords).orEmpty()
        _decisionExecutions.value = recordsJson?.let(LocalStore::decodeDecisionExecutions).orEmpty()
        val restoredRules = rulesJson?.let(LocalStore::decodeRules).orEmpty()
        val previousRuleIds = rules.value.map { it.id }
        // 清空过收纳箱的账号不再自动灌示例数据，否则一重启就"复活"
        val cleared = prefs.getBoolean(storeKey("cleared", id), false)
        completedAt.value = LocalStore.decodeCompleted(completedJson)
        _corrections.value = LocalStore.decodeCorrections(prefs.getString(storeKey("corrections", id), null))

        return viewModelScope.launch {
            notificationRepository.clear()
            restoredRecords.ifEmpty { if (cleared) emptyList() else buildInitialRecords() }
                .forEach { notificationRepository.save(it) }
            previousRuleIds.forEach { ruleRepository.delete(it) }
            restoredRules.ifEmpty { seedRules }.forEach { ruleRepository.save(it) }
        }
    }

    /** 名字和头像也按身份各存一份。 */
    private fun persistProfile() {
        val editor = prefs.edit().putInt(storeKey("avatar"), _avatar.value)
        val nick = _nickname.value
        if (nick.isNullOrBlank()) {
            editor.remove(storeKey("nickname"))
        } else {
            editor.putString(storeKey("nickname"), nick)
        }
        val path = _avatarImagePath.value
        if (path != null && File(path).exists()) {
            val safeId = identity.replace(Regex("[^A-Za-z0-9]"), "_")
            val dest = File(getApplication<Application>().filesDir, "avatar_$safeId.png")
            val copied = runCatching {
                File(path).copyTo(dest, overwrite = true)
                dest
            }.getOrNull()
            if (copied != null) {
                editor.putString(storeKey("avatar_path"), copied.absolutePath)
            } else {
                editor.remove(storeKey("avatar_path"))
            }
        } else {
            editor.remove(storeKey("avatar_path"))
        }
        editor.apply()
    }

    /** 登录后取回这个账号自己的名字和头像；第一次登录就沿用当前这份。 */
    private fun restoreProfile(id: String) {
        val savedName = prefs.getString(storeKey("nickname", id), null)?.takeIf { it.isNotBlank() }
            ?: _nickname.value?.takeIf { it.isNotBlank() }
            ?: "Intent 用户"
        val savedAvatar = prefs.getInt(storeKey("avatar", id), _avatar.value)
        val savedPath = prefs.getString(storeKey("avatar_path", id), null)
            ?.takeIf { File(it).exists() }

        _nickname.value = savedName
        _avatar.value = savedAvatar
        _avatarImagePath.value = savedPath

        val editor = prefs.edit().putString("nickname", savedName).putInt("avatar", savedAvatar)
        if (savedPath != null) editor.putString("avatar_path", savedPath) else editor.remove("avatar_path")
        editor.apply()
        persistProfile()
    }

    /** 回到未登录的本地身份。 */
    private fun restoreGuestProfile() {
        val savedName = prefs.getString(storeKey("nickname", "guest"), null)?.takeIf { it.isNotBlank() }
        val savedAvatar = prefs.getInt(storeKey("avatar", "guest"), 0)
        val savedPath = prefs.getString(storeKey("avatar_path", "guest"), null)
            ?.takeIf { File(it).exists() }

        _nickname.value = savedName
        _avatar.value = savedAvatar
        _avatarImagePath.value = savedPath

        val editor = prefs.edit().putInt("avatar", savedAvatar)
        if (savedName != null) editor.putString("nickname", savedName) else editor.remove("nickname")
        if (savedPath != null) editor.putString("avatar_path", savedPath) else editor.remove("avatar_path")
        editor.apply()
    }

    fun updateAvatar(index: Int) {
        _avatar.value = index
        _avatarImagePath.value = null
        prefs.edit().putInt("avatar", index).remove("avatar_path").apply()
    }

    /** 从相册选一张图，裁成正方形存到本机，之后一直用这张。 */
    fun setAvatarFromGallery(uri: Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val bitmap = app.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: return@runCatching null
                    val side = minOf(bitmap.width, bitmap.height)
                    val cropped = Bitmap.createBitmap(
                        bitmap,
                        (bitmap.width - side) / 2,
                        (bitmap.height - side) / 2,
                        side,
                        side,
                    )
                    val target = Bitmap.createScaledBitmap(cropped, 512, 512, true)
                    val file = File(app.filesDir, "avatar.png")
                    FileOutputStream(file).use { out ->
                        target.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    if (cropped !== bitmap) cropped.recycle()
                    if (target !== cropped) target.recycle()
                    bitmap.recycle()
                    file.absolutePath
                }.getOrNull()
            }
            if (saved != null) {
                _avatarImagePath.value = saved
                prefs.edit().putString("avatar_path", saved).apply()
            }
        }
    }

    fun rename(newName: String) {
        val value = newName.trim().ifBlank { "Intent 用户" }
        _nickname.value = value
        prefs.edit().putString("nickname", value).apply()
    }

    fun setDailyDigest(enabled: Boolean) {
        _dailyDigest.value = enabled
        prefs.edit().putBoolean("daily_digest", enabled).apply()
    }

    fun logout() {
        // 退出前把这一个账号的记录、规则、名字、头像都存进它自己的格子
        persistIdentity()
        persistProfile()
        _phone.value = null
        prefs.edit().remove("phone").apply()
        loadIdentity("guest")
        restoreGuestProfile()
    }

    fun setLowDisturb(enabled: Boolean) {
        _lowDisturb.value = enabled
        prefs.edit().putBoolean("low_disturb", enabled).apply()
    }

    fun setNightQuiet(enabled: Boolean) {
        _nightQuiet.value = enabled
        prefs.edit().putBoolean("night_quiet", enabled).apply()
    }

    fun setRememberTime(value: String) {
        _rememberTime.value = value
        prefs.edit().putString("remember_time", value).apply()
    }

    fun setPreferenceTone(value: String) {
        _preferenceTone.value = value
        prefs.edit().putString("preference_tone", value).apply()
    }

    fun clearCache() {
        _cacheSizeMb.value = 0f
        prefs.edit().putFloat("cache_mb", 0f).apply()
    }

    fun sendFeedback(text: String) {
        if (text.isBlank()) return
        _feedbackSent.value = true
    }

    fun resetFeedbackState() {
        _feedbackSent.value = false
    }

    fun markCorrected(eventId: String) {
        val next = _correctedIds.value + eventId
        _correctedIds.value = next
        prefs.edit().putStringSet("corrected_ids", next).apply()
    }

    /**
     * 记录一次纠正：动作要和原判断不同才会写；原因选「其他」时必须留下说明。
     * 这里只落到本机，不联网；后续的规则建议由界面从这条记录里读出来。
     */
    fun correctDecision(
        record: NotificationRecord,
        toAction: DecisionAction,
        reason: CorrectionReason,
        note: String? = null,
    ) {
        val decision = record.decision
        if (toAction == decision.action) return
        val trimmedNote = note?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        if (reason == CorrectionReason.OTHER && trimmedNote == null) return
        val event = CorrectionEvent(
            correctionId = java.util.UUID.randomUUID().toString(),
            eventId = decision.eventId,
            correctedAtEpochMillis = System.currentTimeMillis(),
            fromAction = decision.action,
            toAction = toAction,
            reason = reason,
            reasonNote = trimmedNote,
            source = decision.source,
            matchedRuleId = decision.matchedRuleId,
            categoryHint = record.envelope.categoryHint,
            sensitiveSignals = record.envelope.sensitiveSignals,
        )
        val next = (_corrections.value + event).takeLast(200)
        _corrections.value = next
        prefs.edit().putString(storeKey("corrections"), LocalStore.encodeCorrections(next)).apply()
        markCorrected(event.eventId)
    }

    private fun buildInitialRecords(): List<NotificationRecord> = FakeNotificationSource.samples().map { envelope ->
        val decision = localDecisionService.decide(envelope, seedRules)
        NotificationRecord(envelope, decision)
    }
}

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val ruleText: String? = null,
)

/** 跟 Intent 聊完之后生效的一条设置 */
data class CustomEntry(
    val id: String,
    val title: String,
    val detail: String,
    val at: String,
)
