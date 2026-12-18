package io.github.lee.brick.kmp.page

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EventChannelTest {

    /** 没有订阅者时发的事件不能丢：页面还没起来就 send 的"跳登录页"必须能收到。 */
    @Test
    fun buffersEventsBeforeAnySubscriber() = runTest {
        val channel = EventChannel<String>()
        channel.send("before-1")
        channel.send("before-2")

        val received = channel.events.take(2).toList()
        assertEquals(listOf("before-1", "before-2"), received)
    }

    /** 事件按发送顺序排队，不重排、不合并。 */
    @Test
    fun keepsOrderAndDoesNotMergeDuplicates() = runTest {
        val channel = EventChannel<Int>()
        listOf(1, 1, 2, 3).forEach { channel.send(it) }

        assertEquals(listOf(1, 1, 2, 3), channel.events.take(4).toList())
    }

    /** 每个事件只被消费一次——状态会重放，事件不能。 */
    @Test
    fun deliversEachEventOnlyOnce() = runTest {
        val channel = EventChannel<String>()
        channel.send("only")

        assertEquals("only", channel.events.first())
        // 通道已空，再取会一直挂；用关闭确认它确实没有留下第二份
        channel.close()
        assertTrue(channel.events.toList().isEmpty())
    }

    /** 页面销毁后 send 不能崩，也不能挂起，返回 false 就够。 */
    @Test
    fun sendAfterCloseReturnsFalse() {
        val channel = EventChannel<String>()
        channel.close()
        assertFalse(channel.send("nobody-cares"))
    }

    /** 关闭后仍能取到关闭前缓冲的事件，收完再结束。 */
    @Test
    fun drainsBufferedEventsAfterClose() = runTest {
        val channel = EventChannel<String>()
        channel.send("a")
        channel.send("b")
        channel.close()

        assertEquals(listOf("a", "b"), channel.events.toList())
    }
}
