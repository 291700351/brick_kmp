package io.github.lee.kmp.apps.baby.feature.track

import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import io.github.lee.kmp.apps.baby.feature.track.model.FeedDetail
import io.github.lee.kmp.apps.baby.feature.track.model.Timeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MIN = 60_000L

class TimelineTest {

    private fun feed(id: String, at: Long) = BabyEvent(
        id = id, kind = EventKind.FEED, startedAt = at, endedAt = at,
        detail = FeedDetail.breast("L", 10), updatedAt = at,
    )

    private fun sleep(id: String, from: Long, to: Long?) = BabyEvent(
        id = id, kind = EventKind.SLEEP, startedAt = from, endedAt = to, updatedAt = from,
    )

    @Test
    fun `没有记录时摘要全空`() {
        val summary = Timeline.summary(emptyList(), now = 10 * MIN)
        assertNull(summary.sinceLastFeedMinutes)
        assertEquals(0, summary.feedCount)
        assertEquals(0L, summary.sleepMinutes)
        assertNull(summary.sleepingSince)
    }

    @Test
    fun `距上次喂奶按最近一条算`() {
        val now = 100 * MIN
        val summary = Timeline.summary(
            listOf(feed("a", 40 * MIN), feed("b", 90 * MIN), sleep("s", 10 * MIN, 20 * MIN)),
            now = now,
        )
        assertEquals(10, summary.sinceLastFeedMinutes)
        assertEquals(2, summary.feedCount)
    }

    @Test
    fun `进行中的睡眠算到 now 为止`() {
        val now = 100 * MIN
        val summary = Timeline.summary(listOf(sleep("s", 40 * MIN, null)), now = now)
        assertEquals(60L, summary.sleepMinutes)
        assertEquals(40 * MIN, summary.sleepingSince)
    }

    @Test
    fun `睡眠只统计与窗口重叠的部分`() {
        val now = 100 * MIN
        // 窗口是"过去 24 小时"，但这里故意用 90 分钟窗口来验证裁剪逻辑
        val summary = Timeline.summary(
            listOf(sleep("s", 0, 60 * MIN)),
            now = now,
            windowMillis = 90 * MIN,
        )
        // 重叠区间是 [10min, 60min] = 50 分钟
        assertEquals(50L, summary.sleepMinutes)
    }

    @Test
    fun `墓碑事件不进摘要也不进时间线`() {
        val now = 100 * MIN
        val deleted = feed("a", 90 * MIN).copy(deleted = true, updatedAt = 95 * MIN)
        val summary = Timeline.summary(listOf(deleted), now = now)
        assertNull(summary.sinceLastFeedMinutes)
        assertTrue(Timeline.recent(listOf(deleted), now).isEmpty())
    }

    @Test
    fun `合并后同 id 多版本只取最新的一条`() {
        val now = 100 * MIN
        val old = feed("a", 90 * MIN).copy(updatedAt = 91 * MIN)
        val new = old.copy(detail = FeedDetail.bottle(120), updatedAt = 95 * MIN)
        val recent = Timeline.recent(listOf(old, new), now)
        assertEquals(1, recent.size)
        assertEquals(FeedDetail.bottle(120), recent.first().detail)
    }
}
