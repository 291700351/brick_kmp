package io.github.lee.kmp.apps.baby.feature.track

import io.github.lee.kmp.apps.baby.feature.track.data.SyncCodec
import io.github.lee.kmp.apps.baby.feature.track.data.toEvents
import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncTest {

    private fun event(id: String, updatedAt: Long, detail: String = "L:10", deleted: Boolean = false) =
        BabyEvent(
            id = id,
            kind = EventKind.FEED,
            startedAt = updatedAt,
            endedAt = updatedAt,
            detail = detail,
            updatedAt = updatedAt,
            deleted = deleted,
        )

    @Test
    fun `本地没有的记录被收下`() {
        val result = SyncCodec.merge(local = emptyList(), remote = listOf(event("a", 10)))
        assertEquals(1, result.added)
        assertEquals(0, result.updated)
        assertEquals(1, result.events.size)
    }

    @Test
    fun `更新时间更晚的覆盖本地`() {
        val local = listOf(event("a", 10, "L:10"))
        val remote = listOf(event("a", 20, "B:120"))
        val result = SyncCodec.merge(local, remote)
        assertEquals(1, result.updated)
        assertEquals("B:120", result.events.single().detail)
    }

    @Test
    fun `更新时间更早的被跳过 不倒退`() {
        val local = listOf(event("a", 20, "B:120"))
        val remote = listOf(event("a", 10, "L:10"))
        val result = SyncCodec.merge(local, remote)
        assertEquals(1, result.skipped)
        assertEquals("B:120", result.events.single().detail)
    }

    @Test
    fun `同一毫秒的冲突保留本地 避免无意义刷写`() {
        val local = listOf(event("a", 10, "L:10"))
        val remote = listOf(event("a", 10, "R:10"))
        val result = SyncCodec.merge(local, remote)
        assertEquals(1, result.skipped)
        assertEquals("L:10", result.events.single().detail)
    }

    @Test
    fun `删除的墓碑能传播 也能被更晚的编辑复活`() {
        val tombstone = event("a", 30, deleted = true)
        val afterDelete = SyncCodec.merge(local = listOf(event("a", 20)), remote = listOf(tombstone))
        assertTrue(afterDelete.events.single().deleted, "删除应该传播过去")

        val revived = SyncCodec.merge(local = listOf(tombstone), remote = listOf(event("a", 40, "L:15")))
        assertEquals(false, revived.events.single().deleted, "最后一次操作是编辑，就该保留")
    }

    @Test
    fun `导出再导入是恒等变换`() {
        val events = listOf(event("a", 10), event("b", 20, "B:90"))
        val text = SyncCodec.encode(events, now = 99, deviceId = "dev-test")
        val decoded = SyncCodec.decode(text).toEvents()
        assertEquals(events, decoded)
    }

    @Test
    fun `缺失可选字段的旧快照也能读`() {
        val old = """
            {"version":1,"exportedAt":5,"deviceId":"x",
             "events":[{"id":"a","kind":"sleep","startedAt":1,"updatedAt":1}]}
        """.trimIndent()
        val decoded = SyncCodec.decode(old).toEvents().single()
        assertEquals(EventKind.SLEEP, decoded.kind)
        assertEquals(null, decoded.endedAt)
        assertEquals(null, decoded.detail)
        assertEquals(false, decoded.deleted)
    }
}
