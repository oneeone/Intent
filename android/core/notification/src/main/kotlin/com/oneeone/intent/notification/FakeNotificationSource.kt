package com.oneeone.intent.notification

import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope

object FakeNotificationSource {
    fun samples(now: Long = System.currentTimeMillis()): List<NotificationEnvelope> = listOf(
        NotificationEnvelope(
            eventId = "fake-logistics",
            notificationKey = "fake|logistics",
            packageName = "com.example.delivery",
            postedAtEpochMillis = now,
            title = "包裹状态更新",
            content = "您的包裹已到达配送站",
            categoryHint = NotificationCategory.LOGISTICS,
            hasOpenAction = true,
        ),
        NotificationEnvelope(
            eventId = "fake-promotion",
            notificationKey = "fake|promotion",
            packageName = "com.example.shop",
            postedAtEpochMillis = now - 1_000,
            title = "限时优惠",
            content = "今日活动即将结束",
            categoryHint = NotificationCategory.PROMOTION,
        ),
        NotificationEnvelope(
            eventId = "fake-message",
            notificationKey = "fake|message",
            packageName = "com.example.chat",
            postedAtEpochMillis = now - 2_000,
            title = "新消息",
            content = "可以帮我确认一下吗",
            categoryHint = NotificationCategory.HUMAN_MESSAGE,
            hasOpenAction = true,
        ),
    )
}
