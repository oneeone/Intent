package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Builds the persisted record for the daily grouped notification.
 *
 * The digest contains counts only. It deliberately does not copy notification titles or bodies
 * into the system notification, so the grouped reminder does not expose message content.
 */
internal object DailyDigestBuilder {
    private const val PACKAGE_NAME = "com.oneeone.intent"
    private const val KEY_PREFIX = "intent|digest|"

    fun key(date: LocalDate): String = KEY_PREFIX + date

    fun build(
        records: List<NotificationRecord>,
        date: LocalDate,
        nowEpochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): NotificationRecord? {
        val digestKey = key(date)
        if (records.any { it.envelope.notificationKey == digestKey }) return null

        val archived = records.filter { record ->
            record.decision.action == DecisionAction.ARCHIVE &&
                !record.envelope.notificationKey.startsWith(KEY_PREFIX) &&
                Instant.ofEpochMilli(record.envelope.postedAtEpochMillis)
                    .atZone(zoneId)
                    .toLocalDate() == date
        }
        if (archived.isEmpty()) return null

        val applicationCount = archived.map { it.envelope.packageName }.toSet().size
        val eventId = "evt-" + digestKey
        val content = "今天收纳 " + archived.size + " 条通知，来自 " + applicationCount + " 个应用。"
        val envelope = NotificationEnvelope(
            eventId = eventId,
            notificationKey = digestKey,
            packageName = PACKAGE_NAME,
            channelId = "intent_digest",
            postedAtEpochMillis = nowEpochMillis,
            title = "今日收纳摘要",
            content = content,
            categoryHint = NotificationCategory.SYSTEM,
            hasOpenAction = true,
        )
        val decision = DecisionResult(
            eventId = eventId,
            action = DecisionAction.ALERT,
            source = DecisionSource.DEFAULT_POLICY,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "DAILY_DIGEST",
            decidedAtEpochMillis = nowEpochMillis,
        )
        return NotificationRecord(envelope, decision)
    }
}
