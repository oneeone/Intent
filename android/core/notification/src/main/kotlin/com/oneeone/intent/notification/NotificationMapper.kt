package com.oneeone.intent.notification

import android.app.Notification
import android.service.notification.StatusBarNotification
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.SensitiveSignal
import java.util.UUID

internal data class RawNotificationSnapshot(
    val notificationKey: String,
    val packageName: String,
    val channelId: String?,
    val postedAtEpochMillis: Long,
    val title: String?,
    val content: String?,
    val expandedContent: String? = null,
    val summaryText: String? = null,
    val textLines: List<String> = emptyList(),
    val androidCategory: String? = null,
    val hasOpenAction: Boolean = false,
)

class NotificationMapper(
    private val eventIdProvider: () -> String = { UUID.randomUUID().toString() },
) {
    fun map(sbn: StatusBarNotification): NotificationEnvelope {
        val notification = sbn.notification
        val extras = notification.extras
        val packageName = sbn.packageName.takeUnless { it.isBlank() } ?: UNKNOWN_PACKAGE_NAME
        val notificationKey = stableNotificationKey(
            sourceKey = sbn.key,
            packageName = packageName,
            userId = sbn.userId,
            notificationId = sbn.id,
            tag = sbn.tag,
        )

        return map(
            RawNotificationSnapshot(
                notificationKey = notificationKey,
                packageName = packageName,
                channelId = notification.channelId,
                postedAtEpochMillis = sbn.postTime,
                title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                content = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                expandedContent = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
                summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
                textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.map { it.toString() }
                    .orEmpty(),
                androidCategory = notification.category,
                hasOpenAction = notification.contentIntent != null,
            ),
        )
    }

    internal fun map(snapshot: RawNotificationSnapshot): NotificationEnvelope {
        val title = snapshot.title.normalized(TITLE_LIMIT)
        val content = selectContent(snapshot).normalized(CONTENT_LIMIT)
        val searchableText = "$title $content"
        val sensitiveSignals = detectSensitiveSignals(searchableText)

        return NotificationEnvelope(
            eventId = eventIdProvider().also {
                require(it.isNotBlank()) { "Notification eventId cannot be blank" }
            }.take(EVENT_ID_LIMIT),
            notificationKey = snapshot.notificationKey.normalized(NOTIFICATION_KEY_LIMIT)
                .ifBlank { FALLBACK_NOTIFICATION_KEY },
            packageName = snapshot.packageName.normalized(PACKAGE_NAME_LIMIT)
                .ifBlank { UNKNOWN_PACKAGE_NAME },
            channelId = snapshot.channelId
                ?.trim()
                ?.take(CHANNEL_ID_LIMIT)
                ?.ifBlank { null },
            postedAtEpochMillis = snapshot.postedAtEpochMillis.coerceAtLeast(0),
            title = title,
            content = content,
            categoryHint = inferCategory(
                androidCategory = snapshot.androidCategory,
                text = searchableText,
                sensitiveSignals = sensitiveSignals,
            ),
            sensitiveSignals = sensitiveSignals,
            hasOpenAction = snapshot.hasOpenAction,
        )
    }

    internal fun stableNotificationKey(
        sourceKey: String?,
        packageName: String,
        userId: Int,
        notificationId: Int,
        tag: String?,
    ): String {
        val stableSourceKey = sourceKey?.trim().orEmpty()
        if (stableSourceKey.isNotEmpty()) return "android|$stableSourceKey".take(NOTIFICATION_KEY_LIMIT)

        val stablePackageName = packageName.normalized(PACKAGE_NAME_LIMIT).ifBlank { UNKNOWN_PACKAGE_NAME }
        return "android|$stablePackageName|$userId|$notificationId|${tag.orEmpty()}"
            .take(NOTIFICATION_KEY_LIMIT)
    }

    private fun selectContent(snapshot: RawNotificationSnapshot): String = sequenceOf(
        snapshot.expandedContent,
        snapshot.content,
        snapshot.textLines
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .ifBlank { null },
        snapshot.summaryText,
    ).filterNotNull().firstOrNull { it.isNotBlank() }.orEmpty()

    private fun inferCategory(
        androidCategory: String?,
        text: String,
        sensitiveSignals: Set<SensitiveSignal>,
    ): NotificationCategory {
        if (SensitiveSignal.OTP in sensitiveSignals) return NotificationCategory.OTP
        if (SensitiveSignal.BANK_CARD in sensitiveSignals || SensitiveSignal.AMOUNT in sensitiveSignals) {
            return NotificationCategory.FINANCE
        }

        val platformCategory = androidCategory.toDomainCategory()
        if (platformCategory != NotificationCategory.UNKNOWN) return platformCategory

        val normalized = text.lowercase()
        return when {
            LOGISTICS_KEYWORDS.any(normalized::contains) -> NotificationCategory.LOGISTICS
            PROMOTION_KEYWORDS.any(normalized::contains) -> NotificationCategory.PROMOTION
            else -> NotificationCategory.UNKNOWN
        }
    }

    private fun String?.toDomainCategory(): NotificationCategory = when (this) {
        Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL -> NotificationCategory.HUMAN_MESSAGE
        Notification.CATEGORY_PROMO, Notification.CATEGORY_RECOMMENDATION -> NotificationCategory.PROMOTION
        Notification.CATEGORY_SYSTEM, Notification.CATEGORY_SERVICE, Notification.CATEGORY_STATUS -> {
            NotificationCategory.SYSTEM
        }
        else -> NotificationCategory.UNKNOWN
    }

    private fun detectSensitiveSignals(text: String): Set<SensitiveSignal> = buildSet {
        val normalized = text.lowercase()
        if (normalized.contains("验证码") || normalized.contains("otp")) add(SensitiveSignal.OTP)
        if (normalized.contains("银行卡") || normalized.contains("bank card")) add(SensitiveSignal.BANK_CARD)
        if (normalized.contains("金额") || AMOUNT_PATTERN.containsMatchIn(text)) add(SensitiveSignal.AMOUNT)
        if (PHONE_PATTERN.containsMatchIn(text)) add(SensitiveSignal.PHONE)
        if (ID_CARD_PATTERN.containsMatchIn(text)) add(SensitiveSignal.ID_CARD)
        if (ORDER_ID_PATTERN.containsMatchIn(text)) add(SensitiveSignal.ORDER_ID)
    }

    private fun String?.normalized(maxLength: Int): String = orEmpty().trim().take(maxLength)

    private companion object {
        const val EVENT_ID_LIMIT = 64
        const val NOTIFICATION_KEY_LIMIT = 256
        const val PACKAGE_NAME_LIMIT = 200
        const val CHANNEL_ID_LIMIT = 100
        const val TITLE_LIMIT = 120
        const val CONTENT_LIMIT = 1000
        const val UNKNOWN_PACKAGE_NAME = "unknown.package"
        const val FALLBACK_NOTIFICATION_KEY = "android|unknown"

        val AMOUNT_PATTERN = Regex("[¥￥$]\\s*\\d")
        val PHONE_PATTERN = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")
        val ID_CARD_PATTERN = Regex("(?<!\\d)\\d{17}[0-9Xx](?!\\d)")
        val ORDER_ID_PATTERN = Regex(
            "(?:订单|运单|order)\\s*(?:号|id)?[：:#\\s-]*[A-Za-z0-9-]{6,}",
            RegexOption.IGNORE_CASE,
        )

        val LOGISTICS_KEYWORDS = listOf("快递", "包裹", "物流", "取件", "派送", "delivery")
        val PROMOTION_KEYWORDS = listOf("优惠", "促销", "折扣", "限时", "领券", "promotion")
    }
}
