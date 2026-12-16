package com.oneeone.intent.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [RuleSnapshotHistory] 的排序与合并语义。
 *
 * 这些断言同时约束 Room 实现：`rule_snapshots` 的查询按 `version DESC, savedAtEpochMillis DESC`
 * 排序，覆盖写走 `REPLACE`，与这里逐条对齐。
 */
class RuleSnapshotHistoryTest {

    private fun snapshot(id: String, version: Int, savedAt: Long = version.toLong()): RuleSnapshot =
        RuleSnapshot(
            rule = Rule(id = id, name = "规则 $id v$version", action = DecisionAction.SILENCE, version = version),
            savedAtEpochMillis = savedAt,
        )

    @Test
    fun `order puts the newest version first`() {
        val ordered = RuleSnapshotHistory.of(
            listOf(snapshot("r1", 1), snapshot("r1", 3), snapshot("r1", 2)),
            "r1",
        )

        assertEquals(listOf(3, 2, 1), ordered.map { it.version })
    }

    @Test
    fun `order breaks version ties by saved time descending`() {
        val ordered = RuleSnapshotHistory.order(
            listOf(snapshot("r1", 2, savedAt = 100), snapshot("r1", 2, savedAt = 300)),
        )

        assertEquals(listOf(300L, 100L), ordered.map { it.savedAtEpochMillis })
    }

    @Test
    fun `merged overwrites the same rule and version instead of appending`() {
        val merged = RuleSnapshotHistory.merged(
            listOf(snapshot("r1", 1), snapshot("r1", 2, savedAt = 200)),
            snapshot("r1", 2, savedAt = 500),
        )

        assertEquals(2, merged.size)
        assertEquals(500L, merged.first().savedAtEpochMillis)
    }

    @Test
    fun `merged keeps different rules apart`() {
        val merged = RuleSnapshotHistory.merged(
            listOf(snapshot("r1", 1), snapshot("r2", 1)),
            snapshot("r3", 1),
        )

        assertEquals(3, merged.size)
    }

    @Test
    fun `latest returns the highest version of the requested rule only`() {
        val snapshots = listOf(snapshot("r1", 1), snapshot("r1", 4), snapshot("r2", 9))

        assertEquals(4, RuleSnapshotHistory.latest(snapshots, "r1")?.version)
        assertEquals(9, RuleSnapshotHistory.latest(snapshots, "r2")?.version)
    }

    @Test
    fun `latest and find return null when nothing matches`() {
        val snapshots = listOf(snapshot("r1", 1))

        assertNull(RuleSnapshotHistory.latest(snapshots, "r-missing"))
        assertNull(RuleSnapshotHistory.find(snapshots, "r1", version = 7))
        assertEquals(1, RuleSnapshotHistory.find(snapshots, "r1", version = 1)?.version)
    }

    @Test
    fun `latestBefore returns the snapshot saved closest before the given time`() {
        val snapshots = listOf(
            snapshot("r1", 1, savedAt = 100),
            snapshot("r1", 2, savedAt = 300),
            snapshot("r1", 3, savedAt = 500),
        )

        assertEquals(2, RuleSnapshotHistory.latestBefore(snapshots, "r1", 400)?.version)
        assertEquals(3, RuleSnapshotHistory.latestBefore(snapshots, "r1", 999)?.version)
    }

    @Test
    fun `latestBefore treats the boundary as inclusive`() {
        val snapshots = listOf(snapshot("r1", 1, savedAt = 100), snapshot("r1", 2, savedAt = 300))

        assertEquals(2, RuleSnapshotHistory.latestBefore(snapshots, "r1", 300)?.version)
    }

    @Test
    fun `latestBefore picks the higher version when save times tie`() {
        val snapshots = listOf(snapshot("r1", 2, savedAt = 200), snapshot("r1", 1, savedAt = 200))

        assertEquals(2, RuleSnapshotHistory.latestBefore(snapshots, "r1", 200)?.version)
    }

    @Test
    fun `latestBefore ignores other rules and times before the first snapshot`() {
        val snapshots = listOf(snapshot("r1", 1, savedAt = 100), snapshot("r2", 9, savedAt = 50))

        assertEquals(1, RuleSnapshotHistory.latestBefore(snapshots, "r1", 100)?.version)
        assertNull(RuleSnapshotHistory.latestBefore(snapshots, "r1", 99))
        assertNull(RuleSnapshotHistory.latestBefore(snapshots, "r-missing", 999))
    }
}
