package com.oneeone.intent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.InMemoryRuleRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.Rule
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.network.CloudResult
import com.oneeone.intent.network.MockCloudGateway
import com.oneeone.intent.notification.FakeNotificationScenario
import com.oneeone.intent.notification.FakeNotificationSource
import com.oneeone.intent.rule.RuleEngine
import com.oneeone.intent.safety.RiskGuard
import com.oneeone.intent.system.FakePlatformCapability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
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

    val healthState = platformCapability.healthState

    val rules = ruleRepository.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), seedRules)

    val records = notificationRepository.observeRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleProtection() {
        viewModelScope.launch {
            val state = platformCapability.healthState.value.appState
            val running = state == AppRunState.RUNNING || state == AppRunState.DEGRADED
            platformCapability.setProtectionEnabled(!running)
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

    fun clearRecords() {
        viewModelScope.launch { notificationRepository.clear() }
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun buildInitialRecords(): List<NotificationRecord> = FakeNotificationSource.samples().map { envelope ->
        val decision = riskGuard.apply(envelope, ruleEngine.decide(envelope, seedRules))
        NotificationRecord(envelope, decision)
    }
}
