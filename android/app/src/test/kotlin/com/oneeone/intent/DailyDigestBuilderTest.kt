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
    fun missingOrSkippedResultRecoversWithoutRecountingOrRepublishing() = runBlocking {
        val saved = build("guest")
        val late = record("android|late", DecisionAction.ARCHIVE, dayStart + 6000, "chat")
        val records = InMemoryNotificationRepository(listOf(item, saved, late))
        val publisher = FakeProxyAlertPublisher()
        val platform = FakePlatformCapability(proxyAlertPublisher = publisher)
        val executor = DecisionActionExecutor(platform)
        fun delivery() = DailyDigestDelivery(records, executor)
        val paused = requireNotNull(delivery().deliver("guest", date, now, emptyMap()) { true })
        assertEquals(DecisionExecutionStatus.SKIPPED, paused.second.status)
        assertTrue(publisher.published.isEmpty())

        platform.setProtectionEnabled(true)
        val published = requireNotNull(delivery().deliver("guest", date, now, mapOf(paused)) { true })
        assertEquals(DecisionExecutionStatus.PUBLISHED, published.second.status)
        assertEquals(saved.envelope.eventId, published.second.eventId)
        val alert = publisher.published.single()
        assertEquals(saved.envelope.notificationKey, alert.notificationTag)
        assertEquals("今日收纳摘要", alert.title)
        assertEquals("今天收纳 1 条通知，来自 1 个应用。", alert.content)
        assertNull(delivery().deliver("guest", date, now, mapOf(published)) { true })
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
        assertNull(delivery.deliver("guest", date, now, emptyMap()) { ++activeChecks == 1 })
        assertTrue(publisher.published.isEmpty())
        val failed = requireNotNull(delivery.deliver("guest", date, now, emptyMap()) { true })
        assertEquals(DecisionExecutionStatus.FAILED, failed.second.status)
        platform.updateSnapshot(ready)
        val recovered = requireNotNull(delivery.deliver("guest", date, now, mapOf(failed)) { true })
        assertEquals(DecisionExecutionStatus.PUBLISHED, recovered.second.status)
        assertEquals(1, publisher.published.size)
        assertEquals(2, records.observeRecords().first().size)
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
        assertEquals(key, requireNotNull(result).first)
        assertEquals(legacy.envelope.eventId, result.second.eventId)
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
