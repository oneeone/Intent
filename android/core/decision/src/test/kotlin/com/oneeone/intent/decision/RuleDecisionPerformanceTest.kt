package com.oneeone.intent.decision

import com.oneeone.intent.model.DecisionAction
import com.oneeone.intent.model.DecisionSource
import com.oneeone.intent.model.NotificationCategory
import com.oneeone.intent.model.NotificationEnvelope
import com.oneeone.intent.model.Rule
import com.oneeone.intent.rule.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * 规则匹配的性能统计（纯 JVM，本地与 CI 都能跑）。
 *
 * 目的：把「两百条规则、每条通知判定一次」的耗时量化成 P50 / P95，作为 B-W3-02 的性能结果。
 * 不是微基准框架：同一进程内预热 + 多次采样，数值用于量级对比，不做硬性性能门禁。
 *
 * 两个场景分开报数：
 * - 命中：用户规则里确有匹配的一批（200 条里有 10 条命中，命中后还要按优先级/版本排序）；
 * - 不命中：规则一条都不匹配（最常见的「没命中任何规则，走默认保护」）。
 */
class RuleDecisionPerformanceTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val clockMillis = LocalDateTime.of(2026, 12, 19, 12, 0)
        .atZone(zone).toInstant().toEpochMilli()

    private fun rule(index: Int) = Rule(
        id = "rule-%04d".format(index),
        name = "规则 $index",
        packageNames = setOf("com.example.app${index % 20}"),
        keywords = setOf("关键词${index % 10}"),
        categories = setOf(NotificationCategory.PROMOTION),
        action = DecisionAction.ARCHIVE,
        priority = index % 100,
        version = 1 + index % 3,
        timeWindow = if (index % 4 == 0) {
            com.oneeone.intent.model.TimeWindow(startMinute = 8 * 60, endMinute = 22 * 60)
        } else {
            null
        },
    )

    private fun envelope(
        packageName: String,
        title: String,
        content: String,
        category: NotificationCategory,
    ) = NotificationEnvelope(
        eventId = "evt-bench",
        notificationKey = "fake|bench|1",
        packageName = packageName,
        postedAtEpochMillis = 1,
        title = title,
        content = content,
        categoryHint = category,
    )

    private data class Stats(val p50Micros: Double, val p95Micros: Double, val p99Micros: Double, val avgMicros: Double, val throughputPerSecond: Long)

    private fun measure(runs: Int = RUNS, block: () -> Unit): Stats {
        repeat(WARMUP) { block() }
        val samples = LongArray(runs) {
            val startedAt = System.nanoTime()
            block()
            System.nanoTime() - startedAt
        }.sortedArray()
        fun percentile(p: Int): Double = samples[(samples.size - 1) * p / 100] / 1_000.0
        val totalNanos = samples.sum()
        return Stats(
            p50Micros = percentile(50),
            p95Micros = percentile(95),
            p99Micros = percentile(99),
            avgMicros = totalNanos / 1_000.0 / runs,
            throughputPerSecond = if (totalNanos == 0L) Long.MAX_VALUE else (runs * 1_000_000_000L / totalNanos),
        )
    }

    @Test
    fun `quantify local decision latency for matching and non matching notifications`() {
        val rules = List(RULE_COUNT) { rule(it) }
        val service = LocalDecisionService(ruleEngine = RuleEngine(clock = { clockMillis }, zoneId = zone))
        val matched = envelope("com.example.app5", "关键词5 限时促销", "全场五折", NotificationCategory.PROMOTION)
        val unmatched = envelope("com.other.app", "外卖到了", "请取餐", NotificationCategory.LOGISTICS)

        // 先确认两个场景的行为对得上，再谈耗时
        val hit = service.decide(matched, rules)
        assertEquals(DecisionAction.ARCHIVE, hit.action)
        assertEquals(DecisionSource.LOCAL_RULE, hit.source)
        assertNotNull(hit.matchedRuleId)
        val miss = service.decide(unmatched, rules)
        assertEquals(DecisionAction.PROTECT, miss.action)
        assertEquals(DecisionSource.DEFAULT_POLICY, miss.source)

        val hitStats = measure { service.decide(matched, rules) }
        val missStats = measure { service.decide(unmatched, rules) }

        println(
            "规则性能 规则数=$RULE_COUNT 采样次数=$RUNS 单次判定(µs)：命中 avg=${hitStats.avgMicros.round1()} p50=${hitStats.p50Micros.round1()} " +
                "p95=${hitStats.p95Micros.round1()} p99=${hitStats.p99Micros.round1()} | " +
                "不命中 avg=${missStats.avgMicros.round1()} p50=${missStats.p50Micros.round1()} p95=${missStats.p95Micros.round1()} " +
                "p99=${missStats.p99Micros.round1()} | 命中吞吐=${hitStats.throughputPerSecond}/s 不命中吞吐=${missStats.throughputPerSecond}/s",
        )

        // 宽松上限：只拦「毫秒级爆掉」的回归，不给共享 CI runner 添抖动风险
        assertTrue("命中路径 P95 超出 5ms：${hitStats.p95Micros}µs", hitStats.p95Micros < 5_000.0)
        assertTrue("不命中路径 P95 超出 5ms：${missStats.p95Micros}µs", missStats.p95Micros < 5_000.0)
    }

    private fun Double.round1(): Double = (this * 10).roundToLong() / 10.0

    private companion object {
        const val RULE_COUNT = 200
        const val WARMUP = 200
        const val RUNS = 500
    }
}
