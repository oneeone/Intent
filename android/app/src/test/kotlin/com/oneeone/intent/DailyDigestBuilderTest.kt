package com.oneeone.intent

import com.oneeone.intent.data.InMemoryNotificationRepository
import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import com.oneeone.intent.system.DecisionActionExecutor
import com.oneeone.intent.system.DecisionExecutionResult
import com.oneeone.intent.system.DecisionExecutionStatus
import com.oneeone.intent.system.FakePlatformCapability
import com.oneeone.intent.system.FakeProxyAlertPublisher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class DailyDigestBuilderTest {
    private val date = LocalDate.of(2026, 12, 22)
    private val dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun digestIsPersistedAsOneStableSystemRecordWithCountsOnly() {
        val digest = DailyDigestBuilder.build(
            accountId = "guest",
            records = listOf(
                record("android|shop|1", DecisionAction.ARCHIVE, dayStart + 1_000, "shop"),
                record("android|chat|2", DecisionAction.ARCHIVE, dayStart + 2_000, "chat"),
                record("android|bank|3", DecisionAction.PROTECT, dayStart + 3_000, "bank"),
            ),
            date = date,
            nowEpochMillis = dayStart + 10_000,
            zoneId = ZoneOffset.UTC,
        )

        requireNotNull(digest)
        assertEquals(DailyDigestBuilder.key("guest", date), digest.envelope.notificationKey)
        assertEquals(digest.envelope.eventId, digest.decision.eventId)
        assertTrue(digest.envelope.eventId.length <= 64)
        assertEquals(DecisionAction.ALERT, digest.decision.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, digest.decision.source)
        assertEquals("DAILY_DIGEST", digest.decision.reasonCode)
        assertEquals("今天收纳 2 条通知，来自 2 个应用。", digest.envelope.content)
        assertEquals(NotificationCategory.SYSTEM, digest.envelope.categoryHint)
    }

    @Test
    fun existingDigestAndEmptyArchiveDoNotCreateAnotherRecord() {
        val existing = record(
            "intent|digest|2026-12-22",
            DecisionAction.ALERT,
            dayStart,
            "com.oneeone.intent",
        )
        assertNull(
            DailyDigestBuilder.build(
                accountId = "guest",
                records = listOf(existing),
                date = date,
                nowEpochMillis = dayStart + 10_000,
                zoneId = ZoneOffset.UTC,
            ),
        )
        assertNull(
            DailyDigestBuilder.build(
                accountId = "guest",
                records = listOf(record("android|shop|1", DecisionAction.PROTECT, dayStart, "shop")),
                date = date,
                nowEpochMillis = dayStart + 10_000,
                zoneId = ZoneOffset.UTC,
            ),
        )
    }

    private val now = date.atTime(9, 0).atZone(ZoneOffset.UTC)
    private val item = record("android|shop", DecisionAction.ARCHIVE, dayStart, "shop")
    private fun build(id: String) = requireNotNull(
        DailyDigestBuilder.build(id, listOf(item), date, dayStart + 5000, now.zone),
    )

    @Test
    fun accountAndDateDetermineTheTagAndEventId() {
        val account = "private-fixture"
        val first = build(account)
        val second = build("other")
        assertEquals(first, build(account))
        assertFalse(first.envelope.notificationKey.contains(account))
        assertNotEquals(first.envelope.notificationKey, second.envelope.notificationKey)
        assertNotEquals(first.decision.eventId, second.decision.eventId)
        assertNotEquals(DailyDigestBuilder.key(account, date.plusDays(1)), first.envelope.notificationKey)
        assertNull(DailyDigestBuilder.build(account, listOf(item, first), date, dayStart + 6000, now.zone))
    }

    @Test
    fun scheduleUsesLocalClockAndCatchesAnOvernightDelayOnce() {
        val time = LocalTime.of(9, 0)
        assertTrue(dueDigestDates(now.minusMinutes(1), time, null).isEmpty())
        assertEquals(listOf(date), dueDigestDates(now, time, null))
        assertEquals(now.plusDays(1), nextDigestAt(now, time))
        val midnight = date.plusDays(1).atStartOfDay(now.zone)
        assertEquals(listOf(date), dueDigestDates(midnight, time, date))
        assertTrue(dueDigestDates(midnight, time, date.plusDays(1)).isEmpty())
        val shanghai = now.withZoneSameInstant(ZoneId.of("Asia/Shanghai"))
        assertEquals(18, nextDigestAt(shanghai, LocalTime.of(18, 0)).hour)
        val beforeDst = LocalDate.of(2026, 3, 7).atTime(time).atZone(ZoneId.of("America/New_York"))
        assertEquals(23L, java.time.Duration.between(beforeDst, nextDigestAt(beforeDst, time)).toHours())
    }

    @Test
    fun missedScheduleCatchesEveryElapsedDateUntilTheNextOccurrence() {
        val time = LocalTime.of(9, 0)
        val nextDayEarly = date.plusDays(1).atTime(8, 50).atZone(now.zone)
        val nextDayLate = date.plusDays(1).atTime(9, 1).atZone(now.zone)
        val twoDaysLate = date.plusDays(2).atTime(9, 1).atZone(now.zone)

        // A stored occurrence is not discarded just because an alarm was missed for more than a day.
        assertEquals(listOf(date), dueDigestDates(nextDayEarly, time, date))
        assertEquals(listOf(date, date.plusDays(1)), dueDigestDates(nextDayLate, time, date))
        assertEquals(
            listOf(date, date.plusDays(1), date.plusDays(2)),
            dueDigestDates(twoDaysLate, time, date),
        )
        assertTrue(dueDigestDates(nextDayEarly, time, date.plusDays(2)).isEmpty())
    }

    @Test
    fun pendingDatesRemainDueBeforeAndAfterTheNextDaysScheduledTime() {
        val time = LocalTime.of(9, 0)
        val nextDayEarly = date.plusDays(1).atTime(8, 50).atZone(now.zone)
        val nextDayLate = date.plusDays(1).atTime(9, 1).atZone(now.zone)
        val pending = setOf(date)

        // Advancing the next occurrence to D+1 must not make failed D disappear before 09:00,
        // and after 09:00 D remains due alongside D+1.
        assertEquals(
            listOf(date),
            pendingDigestDates(pending, dueDigestDates(nextDayEarly, time, date.plusDays(1))),
        )
        assertEquals(
            listOf(date, date.plusDays(1)),
            pendingDigestDates(pending, dueDigestDates(nextDayLate, time, date.plusDays(1))),
        )
        assertEquals(listOf(date, date.plusDays(1)), pendingDigestDates(emptySet(), listOf(date.plusDays(1), date)))
        // No archived items yet today is not final: today stays eligible even though the next
        // occurrence marker has already advanced to tomorrow.
        assertEquals(listOf(date), dueDigestDates(now, time, date.plusDays(1)))
        assertEquals(emptySet<LocalDate>(), decodePendingDigestDates(null))
        assertEquals(setOf(date), decodePendingDigestDates(encodePendingDigestDates(listOf(date, date))))
        assertEquals("$date,${date.plusDays(1)}", encodePendingDigestDates(listOf(date.plusDays(1), date, date)))
    }

    @Test
    fun missingOrSkippedResultRecoversWithoutRecountingOrRepublishing() = runBlocking {
        val saved = build("guest")
        val late = record("android|late", DecisionAction.ARCHIVE, dayStart + 6000, "chat")
        val records = InMemoryNotificationRepository(listOf(item, saved, late))
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        val executor = DecisionActionExecutor(platform)
        fun delivery() = DailyDigestDelivery(records, executor)
        val paused = delivery().deliver("guest", date, now, emptyMap()) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DigestDeliveryOutcome.Executed::class, paused::class)
        assertEquals(DecisionExecutionStatus.SKIPPED, paused.execution.status)
        assertFalse(paused.complete)
        assertTrue(publisher.published.isEmpty())

        platform.setProtectionEnabled(true)
        val published = delivery().deliver(
            "guest", date, now, mapOf(paused.storedKey to paused.execution),
        ) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DecisionExecutionStatus.PUBLISHED, published.execution.status)
        assertTrue(published.complete)
        assertEquals(saved.envelope.eventId, published.execution.eventId)
        val alert = publisher.published.single()
        assertEquals(saved.envelope.notificationKey, alert.notificationTag)
        assertEquals("今日收纳摘要", alert.title)
        assertEquals("今天收纳 1 条通知，来自 1 个应用。", alert.content)
        assertEquals(
            DigestDeliveryOutcome.AlreadyComplete,
            delivery().deliver("guest", date, now, mapOf(published.storedKey to published.execution)) { true },
        )
        assertEquals(1, publisher.published.size)
        assertEquals(1, records.observeRecords().first().count { it.decision.reasonCode == "DAILY_DIGEST" })
    }

    @Test
    fun failedPublicationRetriesAndAccountChangeSuppressesTheOldDelivery() = runBlocking {
        val records = InMemoryNotificationRepository(listOf(item))
        val publisher = FakeProxyAlertPublisher()
        val ready = FakePlatformCapability.defaultFakeSnapshot().copy(protectionEnabled = true)
        val platform = FakePlatformCapability(ready.copy(notificationPostingGranted = false), publisher)
        val delivery = DailyDigestDelivery(records, DecisionActionExecutor(platform))
        var activeChecks = 0
        assertEquals(
            DigestDeliveryOutcome.Deferred,
            delivery.deliver("guest", date, now, emptyMap()) { ++activeChecks == 1 },
        )
        assertTrue(publisher.published.isEmpty())
        val failed = delivery.deliver("guest", date, now, emptyMap()) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DecisionExecutionStatus.FAILED, failed.execution.status)
        assertFalse(failed.complete)
        platform.updateSnapshot(ready)
        val recovered = delivery.deliver(
            "guest", date, now, mapOf(failed.storedKey to failed.execution),
        ) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DecisionExecutionStatus.PUBLISHED, recovered.execution.status)
        assertTrue(recovered.complete)
        assertEquals(1, publisher.published.size)
        assertEquals(2, records.observeRecords().first().size)
    }

    @Test
    fun emptyArchivePublishesNothingButAnUnreadablePersistedDigestIsRetried() = runBlocking {
        val empty = InMemoryNotificationRepository(emptyList())
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        platform.setProtectionEnabled(true)
        val executor = DecisionActionExecutor(platform)
        assertEquals(
            DigestDeliveryOutcome.NoData,
            DailyDigestDelivery(empty, executor).deliver("guest", date, now, emptyMap()) { true },
        )
        assertTrue(empty.observeRecords().first().isEmpty())
        assertTrue(publisher.published.isEmpty())

        // Archived items can still arrive after the chosen time. The same date must remain
        // eligible for today's digest instead of being considered finished after NoData.
        val later = InMemoryNotificationRepository(listOf(item))
        val published = DailyDigestDelivery(later, executor).deliver("guest", date, now, emptyMap()) { true }
        published as DigestDeliveryOutcome.Executed
        assertTrue(published.complete)
        assertEquals(1, publisher.published.size)

        val broken = build("guest").let { original ->
            original.copy(envelope = original.envelope.copy(content = "摘要格式损坏"))
        }
        val records = InMemoryNotificationRepository(listOf(item, broken))
        assertEquals(
            DigestDeliveryOutcome.UnreadableRecord,
            DailyDigestDelivery(records, executor).deliver("guest", date, now, emptyMap()) { true },
        )
    }

    @Test
    fun digestSavedJustBeforeInterruptionIsRecoveredWithoutASecondRecordOrPost() = runBlocking {
        val records = InMemoryNotificationRepository(listOf(item))
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        val executor = DecisionActionExecutor(platform)
        var activeChecks = 0
        val interrupted = DailyDigestDelivery(records, executor).deliver("guest", date, now, emptyMap()) {
            ++activeChecks < 2
        }
        assertEquals(DigestDeliveryOutcome.Deferred, interrupted)
        val saved = records.observeRecords().first().single { it.decision.reasonCode == "DAILY_DIGEST" }
        assertTrue(publisher.published.isEmpty())

        platform.setProtectionEnabled(true)
        val recovered = DailyDigestDelivery(records, executor)
            .deliver("guest", date, now.plusDays(1).withHour(8).withMinute(50), emptyMap()) { true }
        recovered as DigestDeliveryOutcome.Executed
        assertTrue(recovered.complete)
        assertEquals(saved.envelope.eventId, recovered.execution.eventId)
        assertEquals(1, publisher.published.size)
        assertEquals(1, records.observeRecords().first().count { it.decision.reasonCode == "DAILY_DIGEST" })
    }

    @Test
    fun failedDateRecoversOnFollowingDayBeforeAndAfterTheNewDigestTime() = runBlocking {
        val time = LocalTime.of(9, 0)
        val nextDay = date.plusDays(1)
        val nextDayItem = record("android|next-day", DecisionAction.ARCHIVE, dayStart + 86_400_000, "chat")
        val records = InMemoryNotificationRepository(listOf(item, nextDayItem))
        val publisher = FakeProxyAlertPublisher()
        val ready = FakePlatformCapability.defaultFakeSnapshot().copy(protectionEnabled = true)
        val platform = FakePlatformCapability(ready.copy(notificationPostingGranted = false), publisher)
        val executor = DecisionActionExecutor(platform)
        val delivery = DailyDigestDelivery(records, executor)

        val first = delivery.deliver("guest", date, now, emptyMap()) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DecisionExecutionStatus.FAILED, first.execution.status)
        var pending = setOf(date)
        platform.updateSnapshot(ready)

        val early = nextDay.atTime(8, 50).atZone(now.zone)
        val earlyDue = pendingDigestDates(pending, dueDigestDates(early, time, nextDay))
        assertEquals(listOf(date), earlyDue)
        val recovered = delivery.deliver("guest", date, early, mapOf(first.storedKey to first.execution)) { true }
            as DigestDeliveryOutcome.Executed
        assertTrue(recovered.complete)
        assertEquals("$date 收纳摘要", publisher.published.single().title)
        pending = pending - date
        assertTrue(pending.isEmpty())
        assertEquals(
            DigestDeliveryOutcome.AlreadyComplete,
            delivery.deliver("guest", date, early, mapOf(recovered.storedKey to recovered.execution)) { true },
        )

        val late = nextDay.atTime(9, 1).atZone(now.zone)
        val lateDue = pendingDigestDates(pending, dueDigestDates(late, time, nextDay))
        assertEquals(listOf(nextDay), lateDue)
        val nextDigest = delivery.deliver("guest", nextDay, late, mapOf(recovered.storedKey to recovered.execution)) { true }
            as DigestDeliveryOutcome.Executed
        assertTrue(nextDigest.complete)
        assertNotEquals(recovered.execution.eventId, nextDigest.execution.eventId)
        assertEquals(2, publisher.published.size)
        assertEquals(1, publisher.published.count { it.title == "$date 收纳摘要" })
        assertEquals(1, publisher.published.count { it.title == "今日收纳摘要" })
    }

    @Test
    fun restartRebuildsOnlyUnfinishedDatesFromThisAccountsRetainedRecords() = runBlocking {
        val saved = build("guest")
        val key = saved.envelope.notificationKey
        val records = listOf(saved, item, build("other"))
        val publisher = FakeProxyAlertPublisher()
        val ready = FakePlatformCapability.defaultFakeSnapshot().copy(protectionEnabled = true)
        val platform = FakePlatformCapability(ready.copy(proxyAlertAvailable = false), publisher)
        val delivery = DailyDigestDelivery(InMemoryNotificationRepository(records), DecisionActionExecutor(platform))
        val failed = delivery.deliver("guest", date, now, emptyMap()) { true } as DigestDeliveryOutcome.Executed
        assertEquals(DecisionExecutionStatus.UNSUPPORTED, failed.execution.status)
        assertFalse(failed.complete)
        fun pending(results: Map<String, DecisionExecutionResult>) =
            DailyDigestBuilder.unfinishedDates("guest", records, results)

        assertEquals(setOf(date), pending(emptyMap()))
        assertEquals(setOf(date), pending(mapOf(key to failed.execution)))
        assertTrue(DailyDigestBuilder.unfinishedDates("other", listOf(saved), emptyMap()).isEmpty())
        val published = failed.execution.copy(status = DecisionExecutionStatus.PUBLISHED)
        assertEquals(setOf(date), pending(mapOf(key to published.copy(eventId = "another-event"))))
        assertTrue(pending(mapOf(key to published)).isEmpty())
        assertTrue(publisher.published.isEmpty())
    }

    @Test
    fun bothDatesRecoverOnceWhenPermissionReturnsAfterTheSecondDeadline() = runBlocking {
        val tomorrow = date.plusDays(1)
        val nextItem = record("android|second", DecisionAction.ARCHIVE, dayStart + 86_400_000, "chat")
        val repository = InMemoryNotificationRepository(listOf(item, nextItem))
        val publisher = FakeProxyAlertPublisher()
        val ready = FakePlatformCapability.defaultFakeSnapshot().copy(protectionEnabled = true)
        val platform = FakePlatformCapability(ready.copy(notificationPostingGranted = false), publisher)
        val results = mutableMapOf<String, DecisionExecutionResult>()
        var persistedPending = ""
        var scheduled: LocalDate? = null
        suspend fun refresh(at: ZonedDateTime) {
            val delivery = DailyDigestDelivery(repository, DecisionActionExecutor(platform))
            val time = LocalTime.of(9, 0)
            val dates = pendingDigestDates(decodePendingDigestDates(persistedPending), dueDigestDates(at, time, scheduled))
            scheduled = nextDigestAt(at, time).toLocalDate()
            for (day in dates) {
                val outcome = delivery.deliver("guest", day, at, results) { true }
                if (outcome is DigestDeliveryOutcome.Executed) results[outcome.storedKey] = outcome.execution
            }
            persistedPending = encodePendingDigestDates(
                DailyDigestBuilder.unfinishedDates("guest", repository.observeRecords().first(), results),
            )
        }

        refresh(now)
        assertEquals(date.toString(), persistedPending)
        results.clear() // Simulate a missing execution after a process restart.
        refresh(now.plusDays(1).minusMinutes(10))
        assertEquals(date.toString(), persistedPending)
        val late = now.plusDays(1).plusMinutes(1)
        refresh(late)
        assertEquals("$date,$tomorrow", persistedPending)
        assertTrue(publisher.published.isEmpty())
        platform.updateSnapshot(ready)
        refresh(late.plusMinutes(1))
        assertEquals("", persistedPending)
        refresh(late.plusMinutes(2))
        assertEquals(listOf("$date 收纳摘要", "今日收纳摘要"), publisher.published.map { it.title })
        assertEquals(2, repository.observeRecords().first().count { it.decision.reasonCode == "DAILY_DIGEST" })
    }

    @Test
    fun legacyHistoryGetsAnAccountScopedAlertTag() = runBlocking {
        val original = build("guest")
        val key = "intent|digest|$date"
        val legacy = original.copy(
            envelope = original.envelope.copy(notificationKey = key, eventId = "evt-$key"),
            decision = original.decision.copy(eventId = "evt-$key"),
        )
        val records = InMemoryNotificationRepository(listOf(legacy, item))
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        platform.setProtectionEnabled(true)
        val result = DailyDigestDelivery(records, DecisionActionExecutor(platform))
            .deliver("guest", date, now.plusDays(1), emptyMap()) { true }
        require(result is DigestDeliveryOutcome.Executed)
        assertEquals(key, result.storedKey)
        assertEquals(legacy.envelope.eventId, result.execution.eventId)
        assertTrue(result.complete)
        assertEquals(original.envelope.notificationKey, publisher.published.single().notificationTag)
        assertTrue(publisher.published.single().content.startsWith(date.toString()))
        assertEquals(2, records.observeRecords().first().size)
    }

    private fun record(
        key: String,
        action: DecisionAction,
        postedAt: Long,
        packageName: String,
    ) = NotificationRecord(
        envelope = NotificationEnvelope(
            eventId = "event-" + key,
            notificationKey = key,
            packageName = packageName,
            postedAtEpochMillis = postedAt,
            title = "fixture",
            content = "fixture",
        ),
        decision = DecisionResult(
            eventId = "event-" + key,
            action = action,
            source = DecisionSource.LOCAL_RULE,
            risk = RiskLevel.LOW,
            confidence = ConfidenceLevel.HIGH,
            reasonCode = "FIXTURE",
            decidedAtEpochMillis = postedAt,
        ),
    )
}
