package io.github.lee.brick.kmp.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PageTest {

    @Test
    fun cursorDefinesHasMore() {
        assertTrue(Page(listOf(1), nextCursor = "c2").hasMore)
        assertFalse(Page(listOf(1)).hasMore)
        assertTrue(Page.empty<Int>().isEmpty)
    }

    @Test
    fun mapItemsKeepsCursor() {
        val page = Page(listOf(1, 2), nextCursor = "c3").mapItems { it * 10 }
        assertEquals(listOf(10, 20), page.items)
        assertEquals("c3", page.nextCursor)
    }

    @Test
    fun appendConcatenatesAndTakesNewCursor() {
        val merged = Page(listOf(1), nextCursor = "c1").append(Page(listOf(2, 3), nextCursor = null))
        assertEquals(listOf(1, 2, 3), merged.items)
        assertFalse(merged.hasMore)
    }
}
