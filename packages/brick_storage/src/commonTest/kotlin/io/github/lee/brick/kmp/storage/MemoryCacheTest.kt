package io.github.lee.brick.kmp.storage

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MemoryCacheTest {

    @Test
    fun putThenGet() = runTest {
        val c = MemoryCache<String, Int>()
        c.put("a", 1)
        assertEquals(1, c.get("a"))
        assertNull(c.get("missing"))
    }

    @Test
    fun evictsLeastRecentlyUsedWhenOverCapacity() = runTest {
        val c = MemoryCache<String, Int>(maxSize = 2)
        c.put("a", 1)
        c.put("b", 2)
        c.put("c", 3)

        assertNull(c.get("a"), "最久未使用的先被淘汰")
        assertEquals(2, c.get("b"))
        assertEquals(3, c.get("c"))
        assertEquals(2, c.size())
    }

    @Test
    fun get_refreshesRecency() = runTest {
        val c = MemoryCache<String, Int>(maxSize = 2)
        c.put("a", 1)
        c.put("b", 2)

        c.get("a")      // a 续命，b 变成最旧
        c.put("c", 3)

        assertEquals(1, c.get("a"))
        assertNull(c.get("b"))
    }

    @Test
    fun put_existingKeyMovesItToNewest() = runTest {
        val c = MemoryCache<String, Int>(maxSize = 2)
        c.put("a", 1)
        c.put("b", 2)
        c.put("a", 10)  // 覆盖 + 续命

        c.put("c", 3)

        assertEquals(10, c.get("a"))
        assertNull(c.get("b"))
    }

    @Test
    fun getOrPut_computesOnlyOnMiss() = runTest {
        val c = MemoryCache<String, String>()
        var calls = 0

        val first = c.getOrPut("k") { calls++; "v" }
        val second = c.getOrPut("k") { calls++; "v2" }

        assertEquals("v", first)
        assertEquals("v", second)
        assertEquals(1, calls)
    }

    @Test
    fun removeAndClear() = runTest {
        val c = MemoryCache<String, Int>()
        c.put("a", 1)
        c.put("b", 2)

        c.remove("a")
        assertNull(c.get("a"))
        assertEquals(1, c.size())

        c.clear()
        assertEquals(0, c.size())
    }

    @Test
    fun nonPositiveMaxSize_isRejected() {
        assertFailsWith<IllegalArgumentException> { MemoryCache<String, Int>(maxSize = 0) }
    }
}
