package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord
import com.oneeone.intent.model.ConfidenceLevel
import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionResult
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DailyDigestBuilderTest {
    private val date = LocalDate.of(2026, 12, 22)
    private val dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun digestIsPersistedAsOneStableSystemRecordWithCountsOnly() {
        val digest = DailyDigestBuilder.build(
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
        assertEquals("intent|digest|2026-12-22", digest.envelope.notificationKey)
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
                records = listOf(existing),
                date = date,
                nowEpochMillis = dayStart + 10_000,
                zoneId = ZoneOffset.UTC,
            ),
        )
        assertNull(
            DailyDigestBuilder.build(
                records = listOf(record("android|shop|1", DecisionAction.PROTECT, dayStart, "shop")),
                date = date,
                nowEpochMillis = dayStart + 10_000,
                zoneId = ZoneOffset.UTC,
            ),
        )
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
