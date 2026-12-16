package com.oneeone.intent

import com.oneeone.intent.data.NotificationRecord

/**
 * 保留周期的清理口径：通知按发布时间存活，完成状态只跟着活下来的通知存活。
 *
 * 如果完成状态单独按「完成时间 >= cutoff」保留，会留下孤儿 key：一条很旧的通知今天才被
 * 标记完成，通知本身按发布时间被删掉，完成态却留在存储里。之后今日完成数会计入这个 key，
 * 今日完成列表又找不到对应通知，数字和列表对不上；重启或切换身份后还会把这个孤儿状态装回来。
 *
 * 所以这里只按保留下来的通知 key 求交集，完成时间不单独作为保留依据——完成状态没有宿主就
 * 没有意义。清理（[pruneExpiredRecords]）和装载（[loadIdentity]）共用这一份判定，避免两处口径走偏。
 */
internal data class RetentionPlan(
    val keptRecords: List<NotificationRecord>,
    val keptCompleted: Map<String, Long>,
    val removedCount: Int,
    val droppedCompletedCount: Int,
) {
    val keptKeys: Set<String> = keptRecords.mapTo(LinkedHashSet()) { it.envelope.notificationKey }

    /** 有没有真的删掉东西；没有就不必重写存储。 */
    val changed: Boolean = removedCount > 0 || droppedCompletedCount > 0
}

/**
 * @param records 待清理的记录，通常是当前内存里或某个账号存储里的全量记录
 * @param completed notificationKey 到完成时间的时间戳表
 * @param cutoff 保留界线，早于它的记录算过期；[Long.MIN_VALUE] 表示不按时间清理
 */
internal fun planRetention(
    records: List<NotificationRecord>,
    completed: Map<String, Long>,
    cutoff: Long,
): RetentionPlan {
    val kept = records.filter { it.envelope.postedAtEpochMillis >= cutoff }
    val keptKeys = kept.mapTo(LinkedHashSet()) { it.envelope.notificationKey }
    val keptCompleted = completed.filterKeys { it in keptKeys }
    return RetentionPlan(
        keptRecords = kept,
        keptCompleted = keptCompleted,
        removedCount = records.size - kept.size,
        droppedCompletedCount = completed.size - keptCompleted.size,
    )
}