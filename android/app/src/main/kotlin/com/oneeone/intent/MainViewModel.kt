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
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import com.oneeone.intent.notification.FakeNotificationScenario
import com.oneeone.intent.notification.FakeNotificationSource
import com.oneeone.intent.rule.RuleEngine
import com.oneeone.intent.safety.RiskGuard
import com.oneeone.intent.system.FakePlatformCapability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("intent_user", Context.MODE_PRIVATE)

    private val platformCapability = FakePlatformCapability()
    private val ruleEngine = RuleEngine()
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

    private val _draft = MutableStateFlow<RuleDraft?>(null)
    val draft = _draft.asStateFlow()

    private val _compiling = MutableStateFlow(false)
    val compiling = _compiling.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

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
        // 恢复上次的开关状态，避免重新打开应用后又回到默认值
        val savedProtection = prefs.getBoolean("protection", true)
        viewModelScope.launch { platformCapability.setProtectionEnabled(savedProtection) }
    }

    val healthState = platformCapability.healthState

    val rules = ruleRepository.observeRules()
        .stateIn(viewModelScope, SharingStarted.Eagerly, seedRules)

    /** 当前身份：手机号，未登录时是 guest。每个身份各存一套记录、规则和完成状态。 */
    private var identity: String = prefs.getString("identity", null) ?: "guest"

    // 收纳箱里左滑标记完成的记录：通知键 -> 完成时间
    private val completedAt = MutableStateFlow(LocalStore.decodeCompleted(prefs.getString("store_${identity}_completed", null)))

    private val rawRecords = notificationRepository.observeRecords()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 列表按规则优先级从高到低排，同优先级再看时间（新的在前）
    val records = combine(
        rawRecords,
        ruleRepository.observeRules(),
        completedAt,
    ) { list, ruleList, done ->
        val priorityByRule = ruleList.associate { it.id to it.priority }
        list.filterNot { done.containsKey(it.envelope.notificationKey) }
            .sortedWith(
                compareByDescending<NotificationRecord> { record ->
                    priorityByRule[record.decision.matchedRuleId] ?: defaultPriority(record.decision.action)
                }.thenByDescending { it.envelope.postedAtEpochMillis },
            )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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

    private fun isSameDay(a: Long, b: Long): Boolean {
        val left = Calendar.getInstance().apply { timeInMillis = a }
        val right = Calendar.getInstance().apply { timeInMillis = b }
        return left.get(Calendar.YEAR) == right.get(Calendar.YEAR) &&
            left.get(Calendar.DAY_OF_YEAR) == right.get(Calendar.DAY_OF_YEAR)
    }


    private fun defaultPriority(action: DecisionAction): Int = when (action) {
        DecisionAction.PROTECT -> 90
        DecisionAction.ALERT -> 70
        DecisionAction.SILENCE -> 40
        DecisionAction.ARCHIVE -> 40
        DecisionAction.DEFER -> 30
    }

    fun toggleProtection() {
        viewModelScope.launch {
            val state = platformCapability.healthState.value.appState
            val running = state == AppRunState.RUNNING || state == AppRunState.DEGRADED
            platformCapability.setProtectionEnabled(!running)
            prefs.edit().putBoolean("protection", !running).apply()
        }
    }

    fun refreshHealth() {
        viewModelScope.launch { platformCapability.refreshHealth() }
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
                    _draft.value = result.value
                    _message.value = null
                }
                is CloudResult.Failure -> _message.value = "草稿生成失败：${result.code}"
            }
            _compiling.value = false
        }
    }

    fun discardDraft() {
        _draft.value = null
    }

    fun saveDraft(draft: RuleDraft) {
        viewModelScope.launch {
            ruleRepository.save(
                Rule(
                    id = "rule-${System.currentTimeMillis()}",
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
        }
    }

    fun toggleRule(rule: Rule) {
        viewModelScope.launch { ruleRepository.save(rule.copy(enabled = !rule.enabled)) }
    }

    fun deleteRule(id: String) {
        viewModelScope.launch { ruleRepository.delete(id) }
    }

    fun updateRule(rule: Rule) {
        viewModelScope.launch {
            ruleRepository.save(rule.copy(version = rule.version + 1))
        }
    }

    fun simulateIncoming(scenario: FakeNotificationScenario = FakeNotificationScenario.OTP) {
        viewModelScope.launch {
            val envelope = FakeNotificationSource.create(
                scenario = scenario,
                sequence = System.currentTimeMillis() % 100_000,
            )
            val decision = riskGuard.apply(envelope, ruleEngine.decide(envelope, rules.value))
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

    fun clearRecords() {
        viewModelScope.launch { notificationRepository.clear() }
    }

    fun consumeMessage() {
        _message.value = null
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
            .putString(storeKey("records"), LocalStore.encodeRecords(rawRecords.value))
            .putString(storeKey("rules"), LocalStore.encodeRules(rules.value))
            .putString(storeKey("completed"), LocalStore.encodeCompleted(completedAt.value))
            .apply()
    }

    /** 切换到某个身份：把它的记录和规则装进内存，别的账号看不到。 */
    private fun loadIdentity(id: String) {
        val recordsJson = prefs.getString(storeKey("records", id), null)
        val rulesJson = prefs.getString(storeKey("rules", id), null)
        val completedJson = prefs.getString(storeKey("completed", id), null)

        identity = id
        prefs.edit().putString("identity", id).apply()

        val restoredRecords = recordsJson?.let(LocalStore::decodeRecords).orEmpty()
        val restoredRules = rulesJson?.let(LocalStore::decodeRules).orEmpty()
        val previousRuleIds = rules.value.map { it.id }
        completedAt.value = LocalStore.decodeCompleted(completedJson)

        viewModelScope.launch {
            notificationRepository.clear()
            restoredRecords.ifEmpty { buildInitialRecords() }.forEach { notificationRepository.save(it) }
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

    private fun buildInitialRecords(): List<NotificationRecord> = FakeNotificationSource.samples().map { envelope ->
        val decision = riskGuard.apply(envelope, ruleEngine.decide(envelope, seedRules))
        NotificationRecord(envelope, decision)
    }
}


