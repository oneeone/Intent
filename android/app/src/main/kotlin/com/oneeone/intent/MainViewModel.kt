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
import com.oneeone.intent.data.InMemoryRuleSnapshotRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.data.RuleRepository
import com.oneeone.intent.data.RuleSnapshotRepository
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
import com.oneeone.intent.network.CloudGateway
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import com.oneeone.intent.notification.FakeNotificationScenario
import com.oneeone.intent.notification.FakeNotificationSource
import com.oneeone.intent.notification.NotificationAccessController
import com.oneeone.intent.notification.NotificationEventBus
import com.oneeone.intent.notification.NotificationProtectionPreference
import com.oneeone.intent.processing.IngressProcessingResult
import com.oneeone.intent.processing.NotificationIngressProcessor
import com.oneeone.intent.safety.RiskGuard
import com.oneeone.intent.system.AndroidPlatformCapability
import com.oneeone.intent.system.DecisionActionExecutor
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.ui.AppError
import com.oneeone.intent.ui.DefaultAccentHistory
import com.oneeone.intent.ui.UiPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Calendar

/** 一天的毫秒数，保留周期按自然天算。 */
private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/** PRD 8 定的默认保留周期：5 天。 */
const val DefaultRetentionDays = 5

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel @JvmOverloads constructor(
    app: Application,
    private val cloudGateway: CloudGateway =
        (app as? IntentApplication)?.cloudRuntime?.gateway ?: MockCloudGateway(),
) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("intent_user", Context.MODE_PRIVATE)

    private val accessController = NotificationAccessController(app)
    private val protectionPreference = NotificationProtectionPreference(app)
    private val platformCapability = AndroidPlatformCapability(app)
    private val actionExecutor = DecisionActionExecutor(platformCapability)
    private val recordWrites = Mutex()
    private var digestTimer: Job? = null
    private var accountLoad: Job? = null
    private var ingressJob: Job? = null
    private var ingressProcessor: NotificationIngressProcessor? = null
    private val _decisionExecutions = MutableStateFlow<Map<String, DecisionExecutionResult>>(emptyMap())
    internal val decisionExecutions = _decisionExecutions.asStateFlow()
    private val localDecisionService = LocalDecisionService()
    private val riskGuard = RiskGuard()
    private val cloudSuggestionRouter = CloudSuggestionRouter(cloudGateway)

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

    // 数据层真身：每个账号一个 Room 库，切身份换一整套仓储；下面的 rawRecords / rules 跟着切。
    private val accountStores = AccountStores(app)

    /** 核心链路起不来时的说明；页面拿它出一个错误页，而不是白屏。 */
    private val _dataError = MutableStateFlow<AppError?>(null)
    val dataError = _dataError.asStateFlow()

    private var identity: String = prefs.getString("identity", null) ?: "guest"
    private val repositories = MutableStateFlow(openRepositories(identity))
    /** 恢复演示数据的一次性结果提示；页面弹完调 [clearDemoResetMessage]。 */
    private val _demoResetMessage = MutableStateFlow<String?>(null)
    val demoResetMessage = _demoResetMessage.asStateFlow()

    fun clearDemoResetMessage() {
        _demoResetMessage.value = null
    }

    private val notificationRepository: NotificationRepository get() = repositories.value.notifications
    private val ruleRepository: RuleRepository get() = repositories.value.rules

    /**
* 详情页「命中规则」里显示的名字。
     *
     * 规则是可以改名的，通知又是几天前产生的，直接拿当前规则名会张冠李戴。
     * 所以按这条判断的发生时刻去快照里取当时那一版；快照没有（历史从这一版才开始记）
     * 才退回当前规则名，规则已被删除时留 null，页面自己写「规则已删除」。
     */
    private val _detailRuleName = MutableStateFlow<String?>(null)
    val detailRuleName = _detailRuleName.asStateFlow()

    suspend fun loadDetailRuleName(record: NotificationRecord?) {
        _detailRuleName.value = null
        val ruleId = record?.decision?.matchedRuleId
        if (ruleId == null) return
        val decidedAt = record.decision.decidedAtEpochMillis
        val stores = repositories.value
        val currentName = rules.value.firstOrNull { it.id == ruleId }?.name
        try {
            val name = resolveRuleNameAtDecision(
                snapshots = stores.snapshots,
                ruleId = ruleId,
                decidedAtEpochMillis = decidedAt,
                currentName = currentName,
            )
            if (stores === repositories.value) _detailRuleName.value = name
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (stores === repositories.value) onDataLayerFailure(failure)
        }
    }
// 登录页上的两条即时反馈：验证码有没有真的发出去、提交后云端怎么说
    private val _codeRequest = MutableStateFlow(CodeRequestState())
    val codeRequest: StateFlow<CodeRequestState> = _codeRequest.asStateFlow()
    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    /**
     * 开库失败不再让应用直接崩：退回内存仓储先撑住界面，同时挂一条错误说明，
     * 用户能看见「这次的记录不会保存」，也能点重试重新开一次。
     */
    private fun openRepositories(accountId: String, reopen: Boolean = false): AccountRepositories =
        runCatching { if (reopen) accountStores.reopen(accountId) else accountStores.forAccount(accountId) }
            .onFailure {
                _dataError.value = AppError(
                    title = "本地记录打不开",
                    message = "这个账号的数据库没能打开，新增的规则和通知只会留在内存里，重启就没了。" +
                        "可以先重试；一直失败的话，把 Intent 的本地数据清一次再进。",
                    retryLabel = "重新打开",
                )
            }
            .getOrElse { fallbackRepositories() }

    private fun fallbackRepositories(): AccountRepositories = AccountRepositories(
        rules = InMemoryRuleRepository(seedRules),
        notifications = InMemoryNotificationRepository(),
        snapshots = InMemoryRuleSnapshotRepository(),
        persistent = false,
    )

    /** 数据层抛出来的异常统一收口：只挂错误页，不让它继续往上冒到进程。 */
    private fun onDataLayerFailure(cause: Throwable) {
        if (_dataError.value != null) return
        _dataError.value = AppError(
            title = "本地记录打不开",
            message = "这个账号的数据库读不出来，可能是文件损坏、目录不可写，或者版本对不上。" +
                "接下来新增的规则和通知只留在内存里，重启就没了；可以先重试，" +
                "一直失败就把 Intent 的本地数据清一次。",
            retryLabel = "重新打开",
        )
    }

    fun dismissDataError() {
        _dataError.value = null
    }

    /** 用户点「重新打开」：把缓存里那个已经坏掉的库关掉再重新开一份，成功就把错误页撤掉。 */
    fun retryDataLayer() {
        val id = identity
        _dataError.value = null
        loadIdentity(id, reopen = true)
    }
    private val _draft = MutableStateFlow<RuleDraft?>(null)
    val draft = _draft.asStateFlow()

    private val _compiling = MutableStateFlow(false)
    val compiling = _compiling.asStateFlow()

    /** 草稿生成的失败：给用户看的文案 + 是否值得重试。null 表示没有失败。 */
    private val _compileFailure = MutableStateFlow<CompileFailure?>(null)
    val compileFailure = _compileFailure.asStateFlow()

    /** 确认草稿保存中：锁住重复提交，页面成功前不提前跳到「已保存」步骤。 */
    private val _savingDraft = MutableStateFlow(false)
    val savingDraft = _savingDraft.asStateFlow()

    /** 确认草稿保存失败的原因；失败时草稿仍在，用户可以修改或重试。 */
    private val _draftSaveError = MutableStateFlow<String?>(null)
    val draftSaveError = _draftSaveError.asStateFlow()

    data class CompileFailure(val message: String, val retryable: Boolean)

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
        if (savedIdentity == "guest") {
            _phone.value = null
            restoreGuestProfile()
            // 未登录身份也要把上次的记录和规则装回来，否则冷启动会退回样例数据
            loadIdentity("guest")
        } else {
            _phone.value = savedPhone ?: savedIdentity
            loadIdentity(savedIdentity)
            restoreProfile(savedIdentity)
            prefs.edit().putString("phone", _phone.value ?: savedIdentity).apply()
        }
    }

    init {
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

    // 库坏了或打不开时，Room 的 Flow 会把异常抛进收集协程，直接把进程带走。
    // 兜在内层：界面退成空列表、挂错误页，外层 repositories 还活着，重试换了仓储能接着收。
    private val rulesLoaded = MutableStateFlow(false)
    val rules = repositories.flatMapLatest { stores ->
        stores.rules.observeRules().catch { onDataLayerFailure(it); emit(emptyList()) }
    }
        .onEach { rulesLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, seedRules)

    // 收纳箱里左滑标记完成的记录：通知键 -> 完成时间。
    // 通知表（NotificationEntity）没有完成时间这一列，所以这一份仍按账号存在 prefs 里。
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

    private val recordsLoaded = MutableStateFlow(false)
    private val rawRecords = repositories.flatMapLatest { stores ->
        stores.notifications.observeRecords().catch { onDataLayerFailure(it); emit(emptyList()) }
    }
        .onEach { recordsLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 本地库是否已经把第一份数据读出来；主页面据此区分「加载中」和「真的空」。 */
    val dataLoaded = combine(rulesLoaded, recordsLoaded) { rulesReady, recordsReady ->
        rulesReady && recordsReady
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // 列表按规则优先级从高到低排，同优先级再看时间（新的在前）
    val records = combine(
        rawRecords,
        rules,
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

    init {
        viewModelScope.launch {
            dayBoundaryTick.collect { now ->
                val days = _retentionDays.value
                if (days > 0 && rawRecords.value.any { it.envelope.postedAtEpochMillis < now - days * DAY_MILLIS }) {
                    pruneExpiredRecords(days)
                }
            }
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
            platformCapability.setProtectionEnabled(!platformCapability.protectionEnabled.value)
            refreshNotificationHealth()
            if (platformCapability.protectionEnabled.value) {
                accessController.requestReconnect()
                refreshDailyDigest()
            }
        }
    }

    fun refreshHealth() {
        viewModelScope.launch {
            refreshNotificationHealth()
            if (platformCapability.protectionEnabled.value) {
                accessController.requestReconnect()
                refreshDailyDigest()
            }
        }
    }

    fun reconnectListener() {
        viewModelScope.launch {
            accessController.requestReconnect()
            refreshNotificationHealth()
        }
    }

    private suspend fun refreshNotificationHealth(): Boolean {
        platformCapability.refreshHealth()
        val health = healthState.value
        val ready = platformCapability.protectionEnabled.value &&
            health.notificationAccessGranted && health.listenerConnected
        if (!ready) NotificationEventBus.discardPending()
        return ready
    }

    init {
        viewModelScope.launch {
            accessController.observeAccessChanges().collect { granted ->
                if (!granted) {
                    platformCapability.setProtectionEnabled(false)
                    NotificationEventBus.discardPending()
                }
                refreshNotificationHealth()
            }
        }
        viewModelScope.launch {
            NotificationEventBus.connectionState.collect {
                if (refreshNotificationHealth() && bootstrapped) refreshDailyDigest()
            }
        }
    }

    fun proposeRule(text: String) {
        _draftSaveError.value = null
        if (text.isBlank()) {
            _compileFailure.value = CompileFailure("先描述一下你希望怎么处理通知", retryable = false)
            return
        }
        viewModelScope.launch {
            _compiling.value = true
            _compileFailure.value = null
            when (val result = cloudGateway.compileRule(text)) {
                is CloudResult.Success -> {
                    // 从 AI 页来的草稿，名字先用用户原话，确认页还能改
                    _draft.value = if (draftFromAssistant) {
                        result.value.copy(name = text.trim().take(14))
                    } else {
                        result.value
                    }
                }
                // 失败原因照契约里的 recoverable 分：可恢复的给重试，不可恢复的让人换说法
                is CloudResult.Failure -> _compileFailure.value = CompileFailure(
                    message = compileFailureMessage(result.code),
                    retryable = result.recoverable,
                )
            }
            _compiling.value = false
        }
    }

    fun discardDraft() {
        _draft.value = null
        draftFromAssistant = false
        pendingTitle = ""
        pendingDetail = ""
        _draftSaveError.value = null
    }

    fun saveDraft(draft: RuleDraft) {
        if (_savingDraft.value || _draft.value == null) return
        val newId = "rule-${System.currentTimeMillis()}"
        val customEntry = if (draftFromAssistant) {
            CustomEntry(
                id = newId,
                title = pendingTitle.ifBlank { draft.name },
                detail = pendingDetail,
                at = nowText(),
            )
        } else {
            null
        }
        _savingDraft.value = true
        _draftSaveError.value = null
        viewModelScope.launch {
            try {
                val committer = ConfirmedDraftCommitter { rule -> ruleRepository.save(rule) }
                val result = committer.commit(draft, newId, customEntry) { savedCustomEntry ->
                    // 规则已经落库，才把这次对话产生的设置记入「用户自定义」并结束草稿。
                    if (savedCustomEntry != null) addCustomEntry(savedCustomEntry)
                    draftFromAssistant = false
                    pendingTitle = ""
                    pendingDetail = ""
                    _compileFailure.value = null
                    _draft.value = null
                }
                when (result) {
                    is ConfirmedDraftSaveResult.Saved -> Unit
                    is ConfirmedDraftSaveResult.Rejected -> _draftSaveError.value = result.message
                    is ConfirmedDraftSaveResult.Failed -> _draftSaveError.value = result.message
                }
            } finally {
                _savingDraft.value = false
            }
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
        }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch {
            ruleRepository.delete(id)
        }
    }

    fun updateRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(version = rule.version + 1))
        }
    }

    /** 手动填完一条规则直接保存启用，不经过 Intent，也不进「用户自定义」。 */
    fun saveManualRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(version = 1, enabled = true))
        }
    }

    fun simulateIncoming(scenario: FakeNotificationScenario = FakeNotificationScenario.OTP) {
        writeNotificationRecords { stores, id ->
            val envelope = FakeNotificationSource.create(
                scenario = scenario,
                sequence = System.currentTimeMillis() % 100_000,
            )
            val decision = cloudSuggestionRouter.decide(
                envelope = envelope,
                rules = stores.rules.observeRules().first(),
                cloudEnabled = _cloudAiEnabled.value,
            )
            stores.notifications.save(NotificationRecord(envelope, decision))
            maybeCreateDailyDigest(id, stores)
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
        writeNotificationRecords { stores, id ->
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
            stores.notifications.save(NotificationRecord(envelope, decision))
            maybeCreateDailyDigest(id, stores)
        }
    }

    /** 清空收纳箱：通知和已处理记录一起删掉，并把这次清空写进存储，免得下次启动又把示例数据装回来。 */
    fun clearRecords() = clearNotificationHistory(clearCorrections = false)

    /** 云端 AI 分类开关：关掉之后疑难通知只在本机判，正文不离开设备。 */
    fun setCloudAi(enabled: Boolean) {
        _cloudAiEnabled.value = enabled
        prefs.edit().putBoolean("cloud_ai", enabled).apply()
    }

    /** 保留周期：1/5/30 天或 0（不自动清理）。改了周期就立刻按新周期清一次，不等下次启动。 */
    fun setRetentionDays(days: Int) {
        _retentionDays.value = days
        prefs.edit().putInt("retention_days", days).apply()
        pruneExpiredRecords(days)
    }

    private fun pruneExpiredRecords(days: Int) {
        writeNotificationRecords { stores, id ->
            val records = stores.notifications.observeRecords().first()
            if (days != _retentionDays.value) return@writeNotificationRecords
            val cutoff = if (days > 0) System.currentTimeMillis() - days * DAY_MILLIS else Long.MIN_VALUE
            val completed = LocalStore.decodeCompleted(prefs.getString(storeKey("completed", id), null))
            val plan = planRetention(records, completed, cutoff)
            if (plan.removedCount > 0) {
                stores.notifications.deletePostedBefore(cutoff)
            }
            val results = if (stores.persistent) {
                DecisionExecutionStore(prefs, id).retain(plan.keptRecords)
            } else {
                plan.keptRecords.mapNotNull { record ->
                    _decisionExecutions.value.forRecord(record)?.let { record.envelope.notificationKey to it }
                }.toMap()
            }
            prefs.edit().putString(storeKey("completed", id), LocalStore.encodeCompleted(plan.keptCompleted)).apply()
            if (id == identity && stores === repositories.value) {
                if (plan.removedCount > 0) ingressProcessor?.forgetRemovedKeys()
                _decisionExecutions.value = results
                completedAt.value = plan.keptCompleted
            }
        }
    }

    private fun writeNotificationRecords(write: suspend (AccountRepositories, String) -> Unit): Job {
        val id = identity
        val load = accountLoad
        return viewModelScope.launch {
            load?.join()
            recordWrites.withLock {
                if (load !== accountLoad) return@withLock
                try {
                    write(repositories.value, id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (load === accountLoad) onDataLayerFailure(failure)
                }
            }
        }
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
    fun clearLocalData() = clearNotificationHistory(clearCorrections = true)

    private fun clearNotificationHistory(clearCorrections: Boolean) {
        writeNotificationRecords { stores, id ->
            stores.notifications.clear()
            if (stores.persistent) DecisionExecutionStore(prefs, id).write(emptyMap())
            val editor = prefs.edit()
                .remove(storeKey("completed", id))
                .remove(storeKey("digest_pending_dates", id))
                .remove(storeKey("digest_due_date", id))
                .putBoolean(storeKey("cleared", id), true)
            if (clearCorrections) editor.remove(storeKey("corrections", id))
            if (id == identity && stores === repositories.value) {
                ingressProcessor?.forgetRemovedKeys()
                _decisionExecutions.value = emptyMap()
                completedAt.value = emptyMap()
                if (clearCorrections) {
                    _corrections.value = emptyList()
                    editor.remove("ai_corrections").remove("corrected_ids")
                }
            }
            editor.apply()
        }
    }

    /**
     * 设置页的「恢复演示数据」：把当前账号换回刚安装时的样子。
     *
     * 规则、通知、完成态、纠错全部重来，播种标记重置；账号和登录状态不动。
     * 演示前点一次就能回到同一条起跑线，不用卸载重装。
     */
    fun restoreDemoData() {
        viewModelScope.launch {
            val id = identity
            val stores = repositories.value
            // 库内清空与重建同一事务：失败时原数据回滚，偏好与界面状态也不动
            val done = runCatching {
                restoreDemoDataInStores(
                    stores = stores,
                    seedRules = seedRules,
                    initialRecords = buildInitialRecords(),
                )
            }
            if (done.isSuccess) {
                completedAt.value = emptyMap()
                _corrections.value = emptyList()
                prefs.edit()
                    .putString(storeKey("completed", id), LocalStore.encodeCompleted(emptyMap()))
                    .putString(storeKey("corrections", id), LocalStore.encodeCorrections(emptyList()))
                    .putBoolean(storeKey("seeded", id), true)
                    .putBoolean(storeKey("cleared", id), false)
                    .putStringSet("ai_corrections", emptySet())
                    .putStringSet("corrected_ids", emptySet())
                    .apply()
                _demoResetMessage.value = "演示数据已恢复"
            } else {
                _demoResetMessage.value = "恢复失败，请检查本机存储后再试"
            }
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
        // 换身份前把完成状态和纠错记录落到这个身份的格子里，记录和规则本来就在库里
        persistIdentity()
        persistProfile()
        loadIdentity(normalized)
        restoreProfile(normalized)
        _phone.value = normalized
        prefs.edit().putString("phone", normalized).apply()
    }

    /** 点「获取验证码」：先让服务端下发，真的发出去了才开始倒计时。 */
    fun requestLoginCode(phoneNumber: String) {
        val phone = phoneNumber.trim()
        if (!phone.matches(PHONE_PATTERN)) {
            _codeRequest.value = CodeRequestState(error = "手机号得是 11 位")
            return
        }
        _codeRequest.value = CodeRequestState(sending = true)
        viewModelScope.launch {
            _codeRequest.value = when (val result = cloudGateway.requestLoginCode(phone)) {
                is CloudResult.Success -> CodeRequestState(sent = true)
                is CloudResult.Failure -> CodeRequestState(error = loginCodeFailureMessage(result.code))
            }
        }
    }

    /** 提交验证码：云端校验通过才算登录；错了就留在登录页，不再无条件放行。 */
    fun submitLoginCode(phoneNumber: String, code: String) {
        val phone = phoneNumber.trim()
        val value = code.trim()
        if (!phone.matches(PHONE_PATTERN)) {
            _loginError.value = "手机号得是 11 位"
            return
        }
        if (!value.matches(CODE_PATTERN)) {
            _loginError.value = "验证码是 6 位数字"
            return
        }
        viewModelScope.launch {
            when (val result = cloudGateway.loginWithCode(phone, value)) {
                is CloudResult.Success -> {
                    _loginError.value = null
                    _codeRequest.value = CodeRequestState()
                    loginWithPhone(phone)
                }
                is CloudResult.Failure -> _loginError.value = loginCodeFailureMessage(result.code)
            }
        }
    }

    /** 离开登录页时把发送态和报错清掉，下次进来是干净的。 */
    fun clearLoginFeedback() {
        _codeRequest.value = CodeRequestState()
        _loginError.value = null
    }

    /** 用户重新输入就把上次的报错清掉，别让红字一直挂着。 */
    fun clearLoginError() {
        _loginError.value = null
    }

    private fun storeKey(field: String, id: String = identity): String = "store_${id}_$field"

    /** 把当前身份下的完成状态和纠错记录存进它自己的格子；记录和规则在各自的库里，不用再抄一份。 */
    private fun persistIdentity() {
        prefs.edit()
            .putString(storeKey("completed"), LocalStore.encodeCompleted(completedAt.value))
            .putString(storeKey("corrections"), LocalStore.encodeCorrections(_corrections.value))
            .apply()
    }

    /** 切换到某个身份：换一套 Room 仓储，别的账号的记录和规则在这个身份下读不到。 */
    private fun loadIdentity(id: String, reopen: Boolean = false) {
        if (identity != id) (cloudGateway as? SessionCloudGateway)?.invalidate()
        accountLoad?.cancel()
        ingressJob?.cancel()
        ingressProcessor = null
        // Cold start keeps notifications buffered while Room opens. A switch discards the previous account's queue.
        if (identity != id || reopen) NotificationEventBus.discardPending()
        identity = id
        _decisionExecutions.value = emptyMap()
        _detailRuleName.value = null
        prefs.edit().putString("identity", id).apply()
        completedAt.value = LocalStore.decodeCompleted(prefs.getString(storeKey("completed", id), null))
        _corrections.value = LocalStore.decodeCorrections(prefs.getString(storeKey("corrections", id), null))

        if (!reopen) repositories.value = openRepositories(id)
        accountLoad = viewModelScope.launch {
            recordWrites.withLock {
                if (reopen) repositories.value = openRepositories(id, reopen = true)
                val stores = repositories.value
                try {
                    initialiseAccount(id, stores)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    onDataLayerFailure(failure)
                    repositories.value = fallbackRepositories()
                    accountStores.discard(id)
                }
                startNotificationIngress(id, repositories.value)
            }
        }
        refreshDailyDigest()
    }

    private suspend fun initialiseAccount(id: String, stores: AccountRepositories) {
        if (!prefs.getBoolean(storeKey("seeded", id), false)) {
            if (stores.rules.observeRules().first().isEmpty()) {
                seedRules.forEach { stores.rules.save(it) }
            }
            prefs.edit().putBoolean(storeKey("seeded", id), true).apply()
        }
        var records = stores.notifications.observeRecords().first()
        if (records.isEmpty() && !prefs.getBoolean(storeKey("cleared", id), false)) {
            records = buildInitialRecords()
            records.forEach { stores.notifications.save(it) }
        }
        val days = _retentionDays.value
        val cutoff = if (days > 0) System.currentTimeMillis() - days * DAY_MILLIS else Long.MIN_VALUE
        val completed = LocalStore.decodeCompleted(prefs.getString(storeKey("completed", id), null))
        val plan = planRetention(records, completed, cutoff)
        if (plan.removedCount > 0) stores.notifications.deletePostedBefore(cutoff)
        if (plan.changed) {
            prefs.edit().putString(storeKey("completed", id), LocalStore.encodeCompleted(plan.keptCompleted)).apply()
        }
        completedAt.value = plan.keptCompleted
        if (stores.persistent) {
            _decisionExecutions.value = DecisionExecutionStore(prefs, id).retain(plan.keptRecords)
            if (_dailyDigest.value) {
                val key = storeKey("digest_pending_dates", id)
                val pending = decodePendingDigestDates(prefs.getString(key, null))
                val recovered = DailyDigestBuilder.unfinishedDates(id, plan.keptRecords, _decisionExecutions.value)
                if (!pending.containsAll(recovered)) {
                    prefs.edit().putString(key, encodePendingDigestDates(pending + recovered)).apply()
                }
            }
        }
    }

    /** Schedule an inexact system alarm and also use a timer while this process is alive. */
    internal fun refreshDailyDigest(): Job {
        digestTimer?.cancel()
        val time = digestTime()
        val next = time?.let { nextDigestAt(ZonedDateTime.now(), it).toInstant().toEpochMilli() }
        DailyDigestReceiver.schedule(getApplication<Application>(), next)
        if (next != null) {
            digestTimer = viewModelScope.launch {
                delay((next - System.currentTimeMillis()).coerceAtLeast(1L))
                refreshDailyDigest()
            }
        }
        return writeNotificationRecords { stores, id ->
            maybeCreateDailyDigest(id, stores)
        }
    }

    private fun digestTime(): LocalTime? {
        if (!_dailyDigest.value) return null
        return runCatching { LocalTime.parse(_rememberTime.value) }.getOrNull()
    }

    private suspend fun maybeCreateDailyDigest(id: String, stores: AccountRepositories) {
        val time = digestTime() ?: return
        val now = ZonedDateTime.now()
        val scheduleKey = storeKey("digest_due_date", id)
        val pendingKey = storeKey("digest_pending_dates", id)
        val scheduled = prefs.getString(scheduleKey, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val due = dueDigestDates(now, time, scheduled)
        val storedPending = decodePendingDigestDates(prefs.getString(pendingKey, null))
        val dates = pendingDigestDates(storedPending, due)
        var pending = storedPending + due
        val next = nextDigestAt(now, time).toLocalDate()
        if (dates.isNotEmpty() && !refreshNotificationHealth()) return

        fun stillCurrent() = id == identity && stores === repositories.value && time == digestTime()
        // Record every elapsed occurrence before attempting it. Advancing the next occurrence must
        // never discard an incomplete date, including when the process stops after saving a digest.
        if (!stillCurrent()) return
        // A fallback in-memory repository cannot determine whether the account's Room records exist.
        if (stores.persistent && (pending != storedPending || scheduled != next)) {
            val editor = prefs.edit()
            if (pending != storedPending) {
                editor.putString(pendingKey, encodePendingDigestDates(pending))
            }
            if (scheduled != next) editor.putString(scheduleKey, next.toString())
            editor.apply()
        }

        val delivery = DailyDigestDelivery(stores.notifications, actionExecutor)
        for (date in dates) {
            if (!stillCurrent()) return
            val executions = _decisionExecutions.value
            val outcome = delivery.deliver(id, date, now, executions) {
                stillCurrent() && protectionPreference.enabled
            }
            val terminal = when (outcome) {
                is DigestDeliveryOutcome.Executed -> {
                    val updated = executions + (outcome.storedKey to outcome.execution)
                    if (stores.persistent) DecisionExecutionStore(prefs, id).write(updated)
                    if (!stillCurrent()) return
                    _decisionExecutions.value = updated
                    outcome.complete
                }
                DigestDeliveryOutcome.AlreadyComplete,
                DigestDeliveryOutcome.NoData -> true
                DigestDeliveryOutcome.Deferred,
                DigestDeliveryOutcome.UnreadableRecord -> false
            }
            if (!terminal) continue
            // Queue the execution write before removing the retry marker. At startup Room can
            // restore the date if the process exited before SharedPreferences flushed to disk.
            pending = pending - date
            if (stores.persistent && stillCurrent()) {
                val editor = prefs.edit()
                if (pending.isEmpty()) editor.remove(pendingKey) else {
                    editor.putString(pendingKey, encodePendingDigestDates(pending))
                }
                editor.apply()
            }
        }
    }

    private fun startNotificationIngress(id: String, stores: AccountRepositories) {
        val processor = cloudSuggestionRouter.ingress(
            notifications = stores.notifications,
            rulesProvider = { stores.rules.observeRules().first() },
            cloudEnabled = { _cloudAiEnabled.value },
        )
        ingressProcessor = processor
        val executions = DecisionExecutionStore(prefs, id)
        ingressJob = viewModelScope.launch {
            NotificationEventBus.events.collect { envelope ->
                try {
                    recordWrites.withLock {
                        if (ingressProcessor !== processor ||
                            !refreshNotificationHealth() ||
                            !protectionPreference.accepts(envelope.postedAtEpochMillis)
                        ) return@withLock
                        val result = processor.process(envelope) as? IngressProcessingResult.Processed
                            ?: return@withLock
                        if (ingressProcessor !== processor) return@withLock
                        val execution = actionExecutor.execute(envelope.notificationKey, result.record.decision)
                        val updated = _decisionExecutions.value + (envelope.notificationKey to execution)
                        if (stores.persistent) executions.write(updated)
                        _decisionExecutions.value = updated
                        maybeCreateDailyDigest(id, stores)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (ingressProcessor === processor) onDataLayerFailure(failure)
                }
            }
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

    /** 登录后取回这个账号自己的名字和头像；没登录过就还是默认那位。 */
    private fun restoreProfile(id: String) {
        val savedName = prefs.getString(storeKey("nickname", id), null)?.takeIf { it.isNotBlank() }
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
        // 名字和头像挂在账号上，没登录就没地方存，界面会先把人送去登录页
        if (_phone.value == null) return
        _avatar.value = index
        _avatarImagePath.value = null
        prefs.edit()
            .putInt("avatar", index).remove("avatar_path")
            .putInt(storeKey("avatar"), index).remove(storeKey("avatar_path"))
            .apply()
    }

    /** 从相册选一张图，裁成正方形存到本机，之后一直用这张。 */
    fun setAvatarFromGallery(uri: Uri) {
        if (_phone.value == null) return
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
                prefs.edit()
                    .putString("avatar_path", saved)
                    .putString(storeKey("avatar_path"), saved)
                    .apply()
            }
        }
    }

    fun rename(newName: String) {
        // 同上：名称属于账号，未登录的本地身份不提供改名
        if (_phone.value == null) return
        val value = newName.trim().ifBlank { "Intent 用户" }
        _nickname.value = value
        prefs.edit().putString("nickname", value).putString(storeKey("nickname"), value).apply()
    }

    fun setDailyDigest(enabled: Boolean) {
        _dailyDigest.value = enabled
        prefs.edit().putBoolean("daily_digest", enabled)
            .remove(storeKey("digest_due_date")).remove(storeKey("digest_pending_dates")).apply()
        refreshDailyDigest()
    }

    fun logout() {
        (cloudGateway as? SessionCloudGateway)?.invalidate()
        // 退出前把这个账号的完成状态、纠错记录、名字和头像落到它自己的格子里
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
        val time = runCatching { LocalTime.parse(value) }.getOrNull() ?: return
        _rememberTime.value = time.toString()
        prefs.edit().putString("remember_time", time.toString())
            .remove(storeKey("digest_due_date")).apply()
        refreshDailyDigest()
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

/**
 * 解释页要显示的规则名：优先取决策时刻那一版快照，取不到再退回当前规则名。
 *
 * 抽成挂起函数而不是写在 ViewModel 里，是为了用内存版快照仓储直接跑单测。
 */
internal suspend fun resolveRuleNameAtDecision(
    snapshots: RuleSnapshotRepository,
    ruleId: String,
    decidedAtEpochMillis: Long,
    currentName: String?,
): String? = snapshots.latestSnapshotBefore(ruleId, decidedAtEpochMillis)?.rule?.name ?: currentName
/**
 * 云端失败码到用户能读懂的一句话。
 *
 * 文案按「用户下一步能做什么」分，不按服务端错误分类分：能重试的说重试，登不上的说重新登录，
 * 读不懂的让他换个说法。未知码原样带出来，便于对着契约排查。
 */
internal fun compileFailureMessage(code: String): String = when (code) {
    "UNAUTHORIZED", "AUTH_REQUIRED", "TOKEN_EXPIRED" -> "登录状态失效了，重新登录后再试"
    "TIMEOUT", "MODEL_TIMEOUT", "NETWORK_ERROR", "NETWORK_UNREACHABLE", "UNAVAILABLE", "SERVICE_UNAVAILABLE" -> "连不上云端，检查网络后重试"
    "RATE_LIMITED" -> "请求太频繁，等一会儿再试"
    "BAD_REQUEST", "VALIDATION_ERROR", "INVALID_TEXT", "SCHEMA_INVALID" -> "这句话没读懂，换个说法试试"
    "SCHEMA_UNSUPPORTED" -> "和服务端的版本对不上，更新应用后再试"
    "RULE_EXPRESSION_INVALID" -> "这条规则的写法云端理解不了，换个说法再试"
    "REDACTION_REQUIRED" -> "这段描述里有不方便上传的内容，换个说法试试"
    "CONTENT_TOO_LARGE" -> "这段话太长了，精简一下再试"
    "MODEL_OUTPUT_INVALID" -> "云端这次没生成可用的草稿，再试一次"
    "INTERNAL_ERROR" -> "云端出错了，稍后再试"
    else -> "草稿生成失败：$code"
}

private val PHONE_PATTERN = Regex("^1\\d{10}$")
private val CODE_PATTERN = Regex("^\\d{6}$")

/** 登录页的验证码发送状态：正在发、发出去了、或者发失败的原因。 */
data class CodeRequestState(
    val sending: Boolean = false,
    val sent: Boolean = false,
    val error: String? = null,
)

/** 验证码链路的失败原因：错误码由服务端给，这里只负责说人话。 */
internal fun loginCodeFailureMessage(code: String): String = when (code) {
    "HTTP_AUTH_UNSUPPORTED" -> "测试服务暂不提供短信登录，请在设置中连接测试账号"
    "CODE_INVALID" -> "验证码不对，或者已经过期了"
    "CODE_EXPIRED" -> "验证码过期了，重新获取一条"
    "PHONE_INVALID" -> "这个手机号看起来不对"
    "RATE_LIMITED" -> "发得太频繁了，过一会儿再试"
    "NETWORK_UNAVAILABLE", "MODEL_TIMEOUT", "SERVICE_UNAVAILABLE", "INTERNAL_ERROR" -> "连不上云端，检查一下网络再试"
    else -> "登录没成功，再试一次"
}
