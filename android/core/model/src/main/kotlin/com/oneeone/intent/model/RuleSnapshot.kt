package com.oneeone.intent.model

/**
 * 规则在某一时刻的完整副本，用于回溯「这条规则以前是什么样」。
 *
 * 快照只在成功保存规则后产生，是 [Rule] 的只读副本加上保存时刻，不参与规则匹配。
 * 主键语义是 `(ruleId, version)`：同一版本的规则重复保存时覆盖旧快照，而不是并列两条，
 * 否则版本号不动、内容被改过的规则会在历史里出现两份互相矛盾的同版本记录。
 *
 * 删除规则不级联删除快照。历史一旦产生就不再变动，这是「历史可回溯」的前提。
 */
data class RuleSnapshot(
    val rule: Rule,
    val savedAtEpochMillis: Long,
) {
    init {
        require(savedAtEpochMillis >= 0) { "RuleSnapshot savedAtEpochMillis cannot be negative" }
    }

    val ruleId: String get() = rule.id
    val version: Int get() = rule.version
}

/**
 * 快照历史的排序与合并规则，两条仓储实现共用同一套语义。
 *
 * 排序：`version` 降序，最新版本在前；同一版本再按保存时间降序，覆盖写留下的记录排前面。
 * 合并：同一 `(ruleId, version)` 只留一条，后来的覆盖先前的。
 */
object RuleSnapshotHistory {

    fun order(snapshots: List<RuleSnapshot>): List<RuleSnapshot> = snapshots.sortedWith(
        compareByDescending<RuleSnapshot> { it.version }
            .thenByDescending { it.savedAtEpochMillis },
    )

    fun merged(existing: List<RuleSnapshot>, incoming: RuleSnapshot): List<RuleSnapshot> = order(
        existing.filterNot { it.ruleId == incoming.ruleId && it.version == incoming.version } + incoming,
    )

    fun of(snapshots: List<RuleSnapshot>, ruleId: String): List<RuleSnapshot> =
        order(snapshots.filter { it.ruleId == ruleId })

    fun latest(snapshots: List<RuleSnapshot>, ruleId: String): RuleSnapshot? =
        of(snapshots, ruleId).firstOrNull()

    fun find(snapshots: List<RuleSnapshot>, ruleId: String, version: Int): RuleSnapshot? =
        snapshots.firstOrNull { it.ruleId == ruleId && it.version == version }

    /**
     * 取 [ruleId] 在 [beforeEpochMillis] 时刻（含）之前最近保存的一条快照。
     *
     * 边界取闭区间：保存时刻与给定时刻相等也算「之前」，还原某条通知决策当时生效的规则时，
     * 同一毫秒内的保存应当算数。同一毫秒里有多条不同版本的快照时取版本号更大的那条。
     */
    fun latestBefore(snapshots: List<RuleSnapshot>, ruleId: String, beforeEpochMillis: Long): RuleSnapshot? =
        snapshots
            .filter { it.ruleId == ruleId && it.savedAtEpochMillis <= beforeEpochMillis }
            .maxWithOrNull(compareBy<RuleSnapshot> { it.savedAtEpochMillis }.thenBy { it.version })
}
