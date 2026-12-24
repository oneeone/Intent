package com.oneeone.intent

import com.oneeone.intent.data.NotificationRepository
import com.oneeone.intent.system.DecisionActionExecutor
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import com.oneeone.intent.system.DigestSummary
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

internal fun nextDigestAt(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

// A delayed alarm may arrive after midnight. Limit catch-up to the preceding natural day.
internal fun dueDigestDates(now: ZonedDateTime, time: LocalTime, scheduled: LocalDate?): List<LocalDate> {
    val today = now.toLocalDate()
    return buildList {
        if (scheduled == today.minusDays(1)) add(scheduled)
        if (!today.atTime(time).atZone(now.zone).isAfter(now)) add(today)
    }
}

/**
 * Runs under the same account write lock as ingress and history cleanup.
 * The persisted record is the retry marker until the matching event has a published result.
 */
internal class DailyDigestDelivery(
    private val notifications: NotificationRepository,
    private val executor: DecisionActionExecutor,
) {
    suspend fun deliver(
        accountId: String,
        date: LocalDate,
        now: ZonedDateTime,
        executions: Map<String, DecisionExecutionResult>,
        stillActive: () -> Boolean,
    ): Pair<String, DecisionExecutionResult>? {
        val key = DailyDigestBuilder.key(accountId, date)
        val records = notifications.observeRecords().first()
        if (!stillActive()) return null
        val existing = DailyDigestBuilder.existing(records, key, date)
        val record = existing ?: DailyDigestBuilder.build(
            accountId, records, date, now.toInstant().toEpochMilli(), now.zone,
        )?.also { notifications.save(it) } ?: return null

        val storedKey = record.envelope.notificationKey
        val previous = executions[storedKey]
        if (previous?.eventId == record.envelope.eventId && previous.status == DecisionExecutionStatus.PUBLISHED) {
            return null
        }
        if (!stillActive()) return null

        // Recover the original snapshot after interruption, even if more items arrived since.
        val counts = summaryCounts.matchEntire(record.envelope.content) ?: return null
        val summary = DigestSummary(
            count = counts.groupValues[1].toIntOrNull() ?: return null,
            apps = counts.groupValues[2].toIntOrNull() ?: return null,
            previousDate = date.takeUnless { it == now.toLocalDate() },
        )
        return storedKey to executor.execute(key, record.decision, summary)
    }

    private companion object {
        val summaryCounts = Regex("""(?:今天|[0-9-]+)收纳 ([0-9]+) 条通知，来自 ([0-9]+) 个应用。""")
    }
}
