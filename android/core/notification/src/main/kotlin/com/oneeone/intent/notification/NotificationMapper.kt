package com.oneeone.intent.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.SensitiveSignal
import java.util.UUID

class NotificationMapper {
    fun map(sbn: StatusBarNotification): NotificationEnvelope {
        val notification = sbn.notification
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(120)
        val content = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().take(1000)
        return NotificationEnvelope(
            eventId = UUID.randomUUID().toString(),
            notificationKey = sbn.key,
            packageName = sbn.packageName,
            channelId = notification.channelId,
            postedAtEpochMillis = sbn.postTime,
            title = title,
            content = content,
            categoryHint = notification.category.toDomainCategory(),
            sensitiveSignals = detectSensitiveSignals("$title $content"),
            hasOpenAction = notification.contentIntent != null,
        )
    }

    private fun String?.toDomainCategory(): NotificationCategory = when (this) {
        Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL -> NotificationCategory.HUMAN_MESSAGE
        Notification.CATEGORY_PROMO, Notification.CATEGORY_RECOMMENDATION -> NotificationCategory.PROMOTION
        Notification.CATEGORY_SYSTEM, Notification.CATEGORY_SERVICE, Notification.CATEGORY_STATUS -> NotificationCategory.SYSTEM
        else -> NotificationCategory.UNKNOWN
    }

    private fun detectSensitiveSignals(text: String): Set<SensitiveSignal> = buildSet {
        val normalized = text.lowercase()
        if (normalized.contains("验证码") || normalized.contains("otp")) add(SensitiveSignal.OTP)
        if (normalized.contains("银行卡") || normalized.contains("bank card")) add(SensitiveSignal.BANK_CARD)
        if (normalized.contains("金额") || Regex("[¥￥$]\\s*\\d").containsMatchIn(text)) add(SensitiveSignal.AMOUNT)
        if (Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)").containsMatchIn(text)) add(SensitiveSignal.PHONE)
    }
}
