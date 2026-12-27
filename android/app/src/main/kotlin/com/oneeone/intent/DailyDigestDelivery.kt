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

// A stored schedule is the first occurrence that has not been accounted for yet. If the process
// missed several days, keep every elapsed occurrence as due instead of advancing past them.
internal fun dueDigestDates(now: ZonedDateTime, time: LocalTime, scheduled: LocalDate?): List<LocalDate> {
    val today = now.toLocalDate()
    val dates = linkedSetOf<LocalDate>()
    var date = scheduled ?: today
    if (!date.isAfter(today)) {
        while (!date.isAfter(today)) {
            if (!date.atTime(time).atZone(now.zone).isAfter(now)) dates.add(date)
            date = date.plusDays(1)
        }
    }
    // Today's digest may still gain archived items after the first post-schedule refresh. Keep
    // today eligible until midnight even if the next-occurrence marker already moved to tomorrow.
    if (!today.atTime(time).atZone(now.zone).isAfter(now)) dates.add(today)
    return dates.toList()
}

/** Pending dates are independent of the next scheduled occurrence and survive until settled. */
internal fun pendingDigestDates(pending: Set<LocalDate>, dueToday: List<LocalDate>): List<LocalDate> =
    (pending + dueToday).sorted()

internal fun decodePendingDigestDates(raw: String?): Set<LocalDate> =
    raw.orEmpty().split(',').mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

internal fun encodePendingDigestDates(dates: Collection<LocalDate>): String =
    dates.distinct().sorted().joinToString(",") { it.toString() }

internal sealed interface DigestDeliveryOutcome {
    /**
     * [complete] requires both the persisted digest identity and a PUBLISHED execution. An
     * execution with a mismatched event id or any other status remains retryable.
     */
    data class Executed(
        val storedKey: String,
        val execution: DecisionExecutionResult,
        val complete: Boolean,
    ) : DigestDeliveryOutcome

    data object AlreadyComplete : DigestDeliveryOutcome
    data object NoData : DigestDeliveryOutcome
    data object Deferred : DigestDeliveryOutcome
    data object UnreadableRecord : DigestDeliveryOutcome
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
    ): DigestDeliveryOutcome {
        val key = DailyDigestBuilder.key(accountId, date)
        val records = notifications.observeRecords().first()
        if (!stillActive()) return DigestDeliveryOutcome.Deferred
        val existing = DailyDigestBuilder.existing(records, key, date)
        val record = existing ?: DailyDigestBuilder.build(
            accountId, records, date, now.toInstant().toEpochMilli(), now.zone,
        )?.also { notifications.save(it) } ?: return DigestDeliveryOutcome.NoData

        val storedKey = record.envelope.notificationKey
        val previous = executions[storedKey]
        if (previous?.eventId == record.envelope.eventId && previous.status == DecisionExecutionStatus.PUBLISHED) {
            return DigestDeliveryOutcome.AlreadyComplete
        }
        if (!stillActive()) return DigestDeliveryOutcome.Deferred

        // Recover the original snapshot after interruption, even if more items arrived since.
        val counts = summaryCounts.matchEntire(record.envelope.content) ?: return DigestDeliveryOutcome.UnreadableRecord
        val count = counts.groupValues[1].toIntOrNull() ?: return DigestDeliveryOutcome.UnreadableRecord
        val apps = counts.groupValues[2].toIntOrNull() ?: return DigestDeliveryOutcome.UnreadableRecord
        val summary = DigestSummary(
            count = count,
            apps = apps,
            previousDate = date.takeUnless { it == now.toLocalDate() },
        )
        val execution = executor.execute(key, record.decision, summary)
        return DigestDeliveryOutcome.Executed(
            storedKey = storedKey,
            execution = execution,
            complete = execution.eventId == record.envelope.eventId &&
                execution.status == DecisionExecutionStatus.PUBLISHED,
        )
    }

    private companion object {
        val summaryCounts = Regex("""(?:今天|[0-9-]+)收纳 ([0-9]+) 条通知，来自 ([0-9]+) 个应用。""")
    }
}
