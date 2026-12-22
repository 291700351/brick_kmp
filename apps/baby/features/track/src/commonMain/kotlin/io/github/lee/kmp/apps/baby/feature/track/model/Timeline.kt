package io.github.lee.kmp.apps.baby.feature.track.model

/**
 * 今日摘要。这一屏真正要回答的只有四个问题：
 * 上次喂奶多久前、今天喂了几次、睡了多久、换了几次尿布。
 *
 * **v1 的窗口是"过去 24 小时"，不是自然日**：算自然日要时区/夏令时/00:00 边界，
 * 手里没有 kotlinx-datetime 时不值得自己写一遍。等接上日期库再换，摘要结构不用动。
 */
data class TodaySummary(
    val sinceLastFeedMinutes: Int?,
    val feedCount: Int,
    val sleepMinutes: Long,
    val diaperCount: Int,
    /** 正在进行的睡眠开始时间；null = 现在没在睡。UI 用它显示"已睡 xx 分钟"。 */
    val sleepingSince: Long?,
)

object Timeline {

    /** 默认窗口：过去 24 小时。 */
    const val WINDOW_MILLIS: Long = 24L * 60 * 60 * 1000

    /**
     * 纯函数：同一份事件 + 同一个 [now] 永远算出同一个结果，所以能直接单测，
     * 不必去碰数据库或时钟。
     */
    fun summary(
        events: List<BabyEvent>,
        now: Long,
        windowMillis: Long = WINDOW_MILLIS,
    ): TodaySummary {
        val from = now - windowMillis
        val alive = events.filter { !it.deleted && it.startedAt <= now }

        val feeds = alive.filter { it.kind == EventKind.FEED && it.startedAt >= from }
        // 合并多台设备的记录后同一个 id 可能重复出现，按 id 去重后再统计
        val uniqueDiapers = alive
            .filter { it.kind == EventKind.DIAPER && it.startedAt >= from }
            .distinctBy { it.id }

        val lastFeed = feeds.maxOfOrNull { it.startedAt }
        val sleeps = alive.filter { it.kind == EventKind.SLEEP }.distinctBy { it.id }
        val ongoing = sleeps.firstOrNull { it.isOngoingSleep }

        return TodaySummary(
            sinceLastFeedMinutes = lastFeed?.let { ((now - it) / 60_000).toInt() },
            feedCount = feeds.distinctBy { it.id }.size,
            // 所有睡眠都要算，不只是正在睡的那一段：只取 ongoing 会让"刚醒"的摘要变成 0
            // 进行中的那段先当作"到 now 结束"，否则会漏掉当前这一段
            sleepMinutes = sleeps.sumOf { it.copy(endedAt = it.endedAt ?: now).minutesWithin(from, now) },
            diaperCount = uniqueDiapers.size,
            sleepingSince = ongoing?.startedAt,
        )
    }

    /**
     * 时间线展示用：窗口内的记录，按时间倒序。
     *
     * 只保留每种事件**最新的一条**去重（合并快照后会有同 id 多版本），再排序。
     */
    fun recent(
        events: List<BabyEvent>,
        now: Long,
        windowMillis: Long = WINDOW_MILLIS,
    ): List<BabyEvent> {
        val from = now - windowMillis
        return events
            .filter { it.startedAt >= from && it.startedAt <= now }
            .groupBy { it.id }
            .map { (_, versions) -> versions.maxBy { it.updatedAt } }
            .filter { !it.deleted }
            .sortedByDescending { it.startedAt }
    }
}
