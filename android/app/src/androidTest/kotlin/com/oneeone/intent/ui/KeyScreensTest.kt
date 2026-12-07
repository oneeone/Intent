package com.oneeone.intent.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.feature.inbox.InboxDetailScreen
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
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
    fun detail_reason_card_collapsed_shows_reason_only() {
        rule.setContent {
            IntentTheme {
                InboxDetailScreen(record = sampleRecord("包裹状态更新"), onBack = {})
            }
        }
        rule.onNodeWithText("处理原因").assertIsDisplayed()
        rule.onNodeWithText("命中启用的规则", substring = true).assertIsDisplayed()
        // 收起时只留一句原因，展开才有的两行不出现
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
        rule.onNodeWithText("本地规则判断，不上传通知内容").assertIsDisplayed()
    }

    @Test
    fun login_empty_submit_warns_phone_length() {
        rule.setContent {
            IntentTheme {
                LoginScreen(onSubmit = {}, onBack = {}, onOpenPrivacy = {})
            }
        }
        // 页面标题与按钮都叫「登录」，取最后一个（按钮）
        rule.onAllNodesWithText("登录").onLast().performClick()
        rule.onNodeWithText("手机号需要 11 位").assertIsDisplayed()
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
