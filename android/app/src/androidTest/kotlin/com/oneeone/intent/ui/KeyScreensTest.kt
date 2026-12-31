package com.oneeone.intent.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.CodeRequestState
import com.oneeone.intent.feature.health.HealthScreen
import com.oneeone.intent.feature.inbox.InboxDetailScreen
import com.oneeone.intent.feature.rules.RuleCreateScreen
import com.oneeone.intent.feature.rules.RulesScreen
import com.oneeone.intent.model.RuleDraft
import com.oneeone.intent.model.AppRunState
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.HealthState
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.model.Rule as IntentRule
import com.oneeone.intent.model.VerificationLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 关键页面的界面测试：用代码点界面并断言结果，替代纯人工点点点。
 * 运行：./gradlew :app:connectedDebugAndroidTest（需要已启动的模拟器）
 */
@RunWith(AndroidJUnit4::class)
class KeyScreensTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun completed_empty_shows_guidance() {
        rule.setContent {
            IntentTheme {
                CompletedScreen(records = emptyList(), onBack = {})
            }
        }
        rule.onNodeWithText("今日已处理").assertIsDisplayed()
        rule.onNodeWithText("今天还没有处理过通知").assertIsDisplayed()
        rule.onNodeWithText("在收纳箱里向左滑一条，就会记到这里").assertIsDisplayed()
    }

    @Test
    fun completed_with_records_shows_done_tag() {
        rule.setContent {
            IntentTheme {
                CompletedScreen(records = listOf(sampleRecord("包裹状态更新")), onBack = {})
            }
        }
        rule.onNodeWithText("包裹状态更新").assertIsDisplayed()
        rule.onNodeWithText("已完成").assertIsDisplayed()
        rule.onNodeWithText("提醒").assertIsDisplayed()
    }

    @Test
    fun detail_reason_card_collapsed_shows_title_only() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(record = sampleRecord("包裹状态更新"), onBack = {})
            }
        }
        rule.onNodeWithText("处理原因").assertIsDisplayed()
        // 收起时只留卡片标题，四行细节都不出现
        rule.onNodeWithText("命中规则").assertDoesNotExist()
        rule.onNodeWithText("判断来源").assertDoesNotExist()
        rule.onNodeWithText("依据").assertDoesNotExist()
    }

    @Test
    fun detail_reason_card_expands_to_rule_and_basis() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(record = sampleRecord("包裹状态更新"), onBack = {})
            }
        }
        rule.onNodeWithText("处理原因").performClick()
        rule.onNodeWithText("命中规则").assertIsDisplayed()
        rule.onNodeWithText("判断来源").assertIsDisplayed()
        rule.onNodeWithText("本地规则", substring = true).assertIsDisplayed()
        rule.onNodeWithText("置信等级").assertIsDisplayed()
        rule.onNodeWithText("风险").assertIsDisplayed()
        rule.onNodeWithText("依据").assertIsDisplayed()
    }

    @Test
    fun detail_correction_dialog_needs_action_and_reason() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(record = sampleRecord("包裹状态更新"), onBack = {})
            }
        }
        rule.onNodeWithText("判断不对，帮我纠正").performClick()
        rule.onNodeWithText("这次判断不对？").assertIsDisplayed()
        // 这条原本是提醒，所以「提醒我」不该出现在可选项里
        rule.onNodeWithText("提醒我").assertDoesNotExist()
        rule.onNodeWithText("静默不响").assertIsDisplayed()
        rule.onNodeWithText("漏掉了重要的").assertIsDisplayed()
        // 动作和原因都没选时不能提交
        rule.onNodeWithText("记录这次纠正").assertIsNotEnabled()
    }

    @Test
    fun detail_correction_records_and_suggests_rule() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(record = sampleRecord("包裹状态更新"), onBack = {})
            }
        }
        rule.onNodeWithText("判断不对，帮我纠正").performClick()
        rule.onNodeWithText("静默不响").performClick()
        rule.onNodeWithText("规则命中错了").performClick()
        rule.onNodeWithText("记录这次纠正").performClick()
        rule.onNodeWithText("已记录，下次会更准").assertIsDisplayed()
        rule.onNodeWithText("新建一条规则", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun rules_plus_offers_language_and_manual() {
        rule.setContent {
            IntentTheme {
                RulesScreen(
                    rules = emptyList(),
                    onCreateRule = {},
                    onManualCreate = {},
                    onToggleRule = {},
                    onDeleteRule = {},
                    onEditRule = {},
                )
            }
        }
        rule.onNodeWithContentDescription("新建规则").performClick()
        rule.onNodeWithText("自定义规则").assertIsDisplayed()
        rule.onNodeWithText("默认规则").assertIsDisplayed()
    }

    @Test
    fun rules_delete_needs_confirm() {
        val deleted = mutableListOf<String>()
        rule.setContent {
            IntentTheme {
                RulesScreen(
                    rules = listOf(
                        IntentRule(id = "rule-1", name = "家人消息必达", action = DecisionAction.PROTECT, priority = 90),
                    ),
                    onCreateRule = {},
                    onManualCreate = {},
                    onToggleRule = {},
                    onDeleteRule = { deleted += it },
                    onEditRule = {},
                )
            }
        }
        // 点卡片右下角「删除」只弹确认，不能直接删；点「取消」什么都不发生
        rule.onNodeWithText("删除").performClick()
        rule.onNodeWithText("删除这条规则？").assertIsDisplayed()
        rule.onNodeWithText("取消").performClick()
        assertEquals(0, deleted.size)
        rule.onNodeWithText("删除").performClick()
        rule.onNodeWithText("确认删除").performClick()
        assertEquals(listOf("rule-1"), deleted)
    }

    @Test
    fun home_unconfigured_shows_permission_entry() {
        rule.setContent {
            IntentTheme {
                HomeScreen(
                    healthState = fakeHealthState(AppRunState.DEGRADED),
                    rules = emptyList(),
                    records = emptyList(),
                    nickname = null,
                    handledToday = 0,
                    onToggleProtection = {},
                    onOpenRules = {},
                    onOpenInbox = {},
                    onOpenCompleted = {},
                    onOpenRecord = {},
                    accessGranted = false,
                )
            }
        }
        // 没授权时不能显示成「保护中」，要给一条能走的路
        rule.onNodeWithText("未授权").assertIsDisplayed()
        rule.onNodeWithText("去开权限").assertIsDisplayed()
        rule.onNodeWithText("保护中").assertDoesNotExist()
    }

    @Test
    fun home_ready_shows_protection_toggle() {
        rule.setContent {
            IntentTheme {
                HomeScreen(
                    healthState = fakeHealthState(AppRunState.READY_PAUSED),
                    rules = emptyList(),
                    records = emptyList(),
                    nickname = null,
                    handledToday = 0,
                    onToggleProtection = {},
                    onOpenRules = {},
                    onOpenInbox = {},
                    onOpenCompleted = {},
                    onOpenRecord = {},
                    accessGranted = true,
                )
            }
        }
        rule.onNodeWithText("已暂停").assertIsDisplayed()
        rule.onNodeWithText("开启保护").assertIsDisplayed()
    }

    @Test
    fun home_ready_shows_next_step_before_enabling_protection() {
        rule.setContent {
            IntentTheme {
                HomeScreen(
                    healthState = fakeHealthState(AppRunState.READY_PAUSED),
                    rules = emptyList(),
                    records = emptyList(),
                    nickname = null,
                    handledToday = 0,
                    onToggleProtection = {},
                    onOpenRules = {},
                    onOpenInbox = {},
                    onOpenCompleted = {},
                    onOpenRecord = {},
                    accessGranted = true,
                )
            }
        }
        rule.onNodeWithText("下一步 · 开启保护，开始收纳通知").assertIsDisplayed()
    }

    @Test
    fun health_posting_missing_shows_next_step_and_settings_entry() {
        var opened = 0
        rule.setContent {
            IntentTheme {
                HealthScreen(
                    healthState = fakeHealthState(AppRunState.DEGRADED).copy(
                        notificationPostingGranted = false,
                        proxyAlertAvailable = false,
                    ),
                    onToggleProtection = {},
                    onRefresh = {},
                    onBack = {},
                    accessGranted = true,
                    onOpenPostingSettings = { opened += 1 },
                )
            }
        }
        rule.onNodeWithText("下一步").assertIsDisplayed()
        rule.onNodeWithText("通知发送权限不可用", substring = true).assertIsDisplayed()
        rule.onNodeWithText("去开启通知发送").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun detail_failed_posting_jumps_to_settings_and_keeps_history_after_return() {
        var opened = 0
        val granted = mutableStateOf(false)
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(
                    record = sampleRecord("验证码通知"),
                    onBack = {},
                    proxyAlertStatus = "通知发送权限不可用",
                    postingPermissionUnavailable = true,
                    postingPermissionNowGranted = granted.value,
                    onOpenPostingSettings = {
                        opened += 1
                        granted.value = true
                    },
                )
            }
        }
        rule.onNodeWithText("代理提醒：通知发送权限不可用").assertIsDisplayed()
        rule.onNodeWithText("去开启通知发送").performClick()
        assertEquals(1, opened)
        // 从系统设置返回后，历史失败结果仍然保留，只隐藏已经不需要的设置入口
        rule.onNodeWithText("代理提醒：通知发送权限不可用").assertIsDisplayed()
        rule.onNodeWithText("通知发送权限已恢复", substring = true).assertIsDisplayed()
        rule.onNodeWithText("去开启通知发送").assertDoesNotExist()
        assertTrue(granted.value)
    }

    @Test
    fun detail_reason_sentence_visible_without_expanding() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(
                    record = sampleRecord("包裹状态更新"),
                    onBack = {},
                    ruleName = "包裹提醒",
                )
            }
        }
        rule.onNodeWithText("包裹提醒", substring = true).assertIsDisplayed()
        rule.onNodeWithText("命中规则").assertDoesNotExist()
    }

    @Test
    fun privacy_settings_lists_controls_and_clear_confirm() {
        rule.setContent {
            IntentTheme {
                PrivacySettingsScreen(
                    cloudAiEnabled = false,
                    onCloudAiChange = {},
                    retentionDays = 5,
                    onRetentionChange = {},
                    onExport = { null },
                    onClearLocalData = {},
                    onBack = {},
                )
            }
        }
        // 云端默认关着，周期默认 5 天，导出和清除都要能点到
        rule.onNodeWithText("云端 AI 分类").assertIsDisplayed()
        rule.onNodeWithText("5 天").assertIsDisplayed()
        rule.onNodeWithText("导出本机数据").assertIsDisplayed()
        rule.onNodeWithText("清除本机数据").performClick()
        // 清除前必须把删什么、留什么摊开说清楚
        rule.onNodeWithText("会删除：").assertIsDisplayed()
        rule.onNodeWithText("· 已建好的规则").assertIsDisplayed()
    }

    @Test
    fun ruleSaveWaitsForCommitAndAllowsRetryAfterFailure() {
        val draft = mutableStateOf<RuleDraft?>(RuleDraft(
            name = "促销收纳",
            keywords = setOf("优惠"),
            action = DecisionAction.ARCHIVE,
            priority = 50,
            confidence = ConfidenceLevel.MEDIUM,
        ))
        val saving = mutableStateOf(false)
        val failure = mutableStateOf<String?>(null)
        rule.setContent {
            IntentTheme {
                RuleCreateScreen(
                    draft = draft.value,
                    compiling = false,
                    saving = saving.value,
                    saveErrorMessage = failure.value,
                    onPropose = {},
                    onSave = { saving.value = true },
                    onDiscard = {},
                    onBack = {},
                )
            }
        }
        rule.onNodeWithText("确认并保存").performScrollTo().performClick()
        rule.onNodeWithText("正在保存…").assertIsNotEnabled()
        rule.onNodeWithText("重新描述").assertIsNotEnabled()
        rule.onNodeWithText("规则已保存").assertDoesNotExist()
        rule.runOnIdle {
            failure.value = "规则保存失败，草稿已保留，请重试。"
            saving.value = false
        }
        rule.onNodeWithText("规则保存失败，草稿已保留，请重试。").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("规则已保存").assertDoesNotExist()
        rule.onNodeWithText("确认并保存").performScrollTo().performClick()
        rule.runOnIdle {
            failure.value = null
            draft.value = null
            saving.value = false
        }
        rule.onNodeWithText("规则已保存").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settings_demo_restore_needs_confirm() {
        var restored = 0
        rule.setContent {
            IntentTheme {
                SettingsScreen(
                    nickname = "测试",
                    phone = "13800000000",
                    cacheSizeMb = 0f,
                    onClearCache = {},
                    onLogout = {},
                    onOpenPrivacy = {},
                    onOpenPrivacySettings = {},
                    onOpenHealth = {},
                    onOpenCorrection = {},
                    onRestoreDemoData = { restored += 1 },
                    onBack = {},
                )
            }
        }
        rule.onNodeWithText("恢复演示数据").performScrollTo().performClick()
        // 覆盖当前账号的数据，必须先确认一次，点「取消」不能真的动
        rule.onNodeWithText("恢复演示数据？").assertIsDisplayed()
        rule.onNodeWithText("取消").performClick()
        assertEquals(0, restored)
        rule.onNodeWithText("恢复演示数据").performScrollTo().performClick()
        rule.onNodeWithText("恢复").performClick()
        assertEquals(1, restored)
    }

    private fun fakeHealthState(state: AppRunState): HealthState = HealthState(
        appState = state,
        notificationAccessGranted = true,
        policyAccessGranted = true,
        notificationPostingGranted = true,
        listenerConnected = true,
        preSilenceAvailable = false,
        proxyAlertAvailable = true,
        verificationLevel = VerificationLevel.FAKE_ONLY,
    )

    @Test
    fun login_empty_form_blocks_requests_and_shows_validation() {
        var requested = 0
        var submitted = 0
        rule.setContent {
            IntentTheme {
                LoginScreen(
                    codeRequest = CodeRequestState(),
                    loginError = null,
                    onRequestCode = { requested += 1 },
                    onClearError = {},
                    onSubmit = { _, _ -> submitted += 1 },
                    onBack = {},
                    onOpenPrivacy = {},
                )
            }
        }
        rule.onNodeWithText("获取验证码").assertIsNotEnabled()
        // 页面标题与按钮都叫「登录」，取最后一个（按钮）
        rule.onAllNodesWithText("登录").onLast().assertIsEnabled().performClick()
        rule.onNodeWithText("手机号需要 11 位").assertIsDisplayed()
        assertEquals(0, requested)
        assertEquals(0, submitted)
    }

    private fun sampleRecord(title: String): NotificationRecord = NotificationRecord(
        envelope = NotificationEnvelope(
            eventId = "event-$title",
            notificationKey = "key-$title",
            packageName = "com.demo.app",
            postedAtEpochMillis = 1_700_000_000_000,
            title = title,
            content = "您的包裹已到达配送站",
        ),
        decision = DecisionResult(
            eventId = "event-$title",
            action = DecisionAction.ALERT,
            source = DecisionSource.LOCAL_RULE,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "LOCAL_RULE_MATCHED",
            decidedAtEpochMillis = 1_700_000_000_000,
        ),
    )
}
