package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import com.oneeone.intent.system.DigestSummary
import java.security.MessageDigest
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

    // 128 bits keeps the event id within the 64-character contract. Never use the phone as a tag.
    fun key(accountId: String, date: LocalDate): String {
        val account = MessageDigest.getInstance("SHA-256").digest(accountId.toByteArray())
            .take(16).joinToString("") { "%02x".format(it) }
        return "$KEY_PREFIX$account|$date"
    }

    fun existing(records: List<NotificationRecord>, key: String, date: LocalDate): NotificationRecord? =
        records.firstOrNull { it.envelope.notificationKey == key }
            // An upgrade must not create a second record in the same account database.
            ?: records.firstOrNull {
                it.envelope.notificationKey == "$KEY_PREFIX$date" && it.decision.reasonCode == "DAILY_DIGEST"
            }

    // A previous version could advance the schedule before recording an execution. Rebuild
    // the retry set from retained Room rows, even when no pending preference survived.
    fun unfinishedDates(
        accountId: String,
        records: List<NotificationRecord>,
        executions: Map<String, DecisionExecutionResult>,
    ): Set<LocalDate> = buildSet {
        for (record in records) {
            val envelope = record.envelope
            val storedKey = envelope.notificationKey
            if (record.decision.reasonCode != "DAILY_DIGEST" || !storedKey.startsWith(KEY_PREFIX)) continue
            val result = executions[storedKey]
            if (result?.eventId == envelope.eventId && result.status == DecisionExecutionStatus.PUBLISHED) continue
            val date = runCatching { LocalDate.parse(storedKey.substringAfterLast('|')) }.getOrNull() ?: continue
            if (storedKey == "$KEY_PREFIX$date" || storedKey == key(accountId, date)) add(date)
        }
    }

    fun build(
        accountId: String,
        records: List<NotificationRecord>,
        date: LocalDate,
        nowEpochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): NotificationRecord? {
        val digestKey = key(accountId, date)
        if (existing(records, digestKey, date) != null) return null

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
        val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
        val summary = DigestSummary(archived.size, applicationCount, date.takeUnless { it == today })
        val envelope = NotificationEnvelope(
            eventId = eventId,
            notificationKey = digestKey,
            packageName = PACKAGE_NAME,
            channelId = "intent_digest",
            postedAtEpochMillis = nowEpochMillis,
            title = summary.title,
            content = summary.content,
            categoryHint = NotificationCategory.SYSTEM,
            hasOpenAction = false,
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
