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
import com.oneeone.intent.notification.FakeNotificationSource
import com.oneeone.intent.rule.RuleEngine
import com.oneeone.intent.safety.RiskGuard
import com.oneeone.intent.system.FakePlatformCapability
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
    private val platformCapability = FakePlatformCapability()
    private val ruleRepository = InMemoryRuleRepository()
    private val ruleEngine = RuleEngine()
    private val riskGuard = RiskGuard()
    private val notificationRepository = InMemoryNotificationRepository(
        initial = FakeNotificationSource.samples().map { envelope ->
            val decision = riskGuard.apply(envelope, ruleEngine.decide(envelope, emptyList()))
            NotificationRecord(envelope, decision)
        },
    )

    val healthState = platformCapability.healthState
    val rules = ruleRepository.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val records = notificationRepository.observeRecords().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleProtection() {
        viewModelScope.launch {
            val currentlyPaused = platformCapability.healthState.value.appState == AppRunState.READY_PAUSED
            platformCapability.setProtectionEnabled(currentlyPaused)
        }
    }

    fun addSampleRule() {
        viewModelScope.launch {
            ruleRepository.save(
                Rule(
                    id = "sample-promotion",
                    name = "促销通知安静收纳",
                    categories = setOf(NotificationCategory.PROMOTION),
                    keywords = setOf("优惠", "促销"),
                    action = DecisionAction.ARCHIVE,
                    priority = 50,
                ),
            )
        }
    }
}
