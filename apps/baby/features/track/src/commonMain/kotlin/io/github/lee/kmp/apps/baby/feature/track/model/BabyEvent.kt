package io.github.lee.kmp.apps.baby.feature.track.model

/**
 * 一条育儿记录。**只有三种事件，不做可扩展的事件类型**：
 * 喂养、睡眠、尿布是 0–12 个月里 95% 的日常，其它（体温、用药、身高体重）等有了真实需求再加，
 * 提前抽象成 `Map<String, Any>` 只会让每条 SQL 和每个页面都要处理未知字段。
 *
 * 字段含义：
 * - [startedAt] / [endedAt]：epoch 毫秒。睡眠有结束时间，喂养和尿布是一次性打点（endedAt 为 null）；
 * - [detail]：用字符串编码小差异（喂奶 `L:12` / `R:8` / `B:90`，尿布 `PEE` / `POO` / `BOTH`），
 *   不另建三张表——它们共用同一条时间线，分开存之后"今天都发生了什么"要 union 三次；
 * - [updatedAt]：**同步的唯一依据**（last-write-wins）。本地每次改动都要刷新它，否则合并时会输给旧数据；
 * - [deleted]：墓碑。删除不能真删行——另一台设备没收到删除时会把记录重新推回来。
 */
data class BabyEvent(
    val id: String,
    val kind: EventKind,
    val startedAt: Long,
    val endedAt: Long? = null,
    val detail: String? = null,
    val updatedAt: Long = startedAt,
    val deleted: Boolean = false,
) {

    /** 正在进行的睡眠：没有结束时间，且没被删。 */
    val isOngoingSleep: Boolean get() = kind == EventKind.SLEEP && endedAt == null && !deleted

    /** 进入合并时用的"有效时长"，没有结束时间的按 [now] 截断。 */
    fun minutesWithin(from: Long, to: Long): Long {
        if (deleted) return 0
        val start = maxOf(startedAt, from)
        val end = minOf(endedAt ?: to, to)
        return if (end <= start) 0 else (end - start) / 60_000
    }
}

enum class EventKind(val wire: String) {
    FEED("feed"),
    SLEEP("sleep"),
    DIAPER("diaper"),
    ;

    companion object {
        fun of(wire: String): EventKind =
            entries.firstOrNull { it.wire == wire }
                ?: error("未知事件类型 '$wire'，库文件可能来自更新版本")
    }
}

/** 喂养方式的编码。用字符串而不是序号：库里的值要能被人肉眼读懂，序号一改历史全错。 */
object FeedDetail {

    fun breast(side: String, minutes: Int): String = "$side:$minutes"

    fun bottle(millilitre: Int): String = "B:$millilitre"

    /** 给 UI 的一句话，认不出来就原样返回（比崩掉好）。 */
    fun describe(detail: String?): String {
        if (detail.isNullOrBlank()) return "喂奶"
        val (head, tail) = detail.split(':', limit = 2).let { it.first() to it.getOrNull(1) }
        return when (head) {
            "L" -> "左侧 ${tail ?: "?"} 分钟"
            "R" -> "右侧 ${tail ?: "?"} 分钟"
            "B" -> "瓶喂 ${tail ?: "?"} ml"
            else -> detail
        }
    }
}

/** 尿布的编码，理由同 [FeedDetail]。 */
object DiaperDetail {

    const val PEE = "PEE"
    const val POO = "POO"
    const val BOTH = "BOTH"

    fun describe(detail: String?): String = when (detail) {
        PEE -> "尿"
        POO -> "便"
        BOTH -> "尿 + 便"
        else -> "换尿布"
    }
}
