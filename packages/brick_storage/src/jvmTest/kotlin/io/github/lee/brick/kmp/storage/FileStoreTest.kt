package io.github.lee.brick.kmp.storage

import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileStoreTest {

    private lateinit var dir: File
    private lateinit var store: FileStore

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("brick-store").toFile()
        store = FileStore(dir)
    }

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun roundTrip() = runTest {
        assertNull(store.getString("orders"))

        store.putString("orders", """{"a":1}""")

        assertEquals("""{"a":1}""", store.getString("orders"))
    }

    @Test
    fun overwriteReplacesContent() = runTest {
        store.putString("k", "v1")
        store.putString("k", "v2")

        assertEquals("v2", store.getString("k"))
        assertEquals(1, dir.listFiles()!!.count { it.name.endsWith(".txt") }, "原子替换不该留下临时文件")
    }

    @Test
    fun trickyKeysDoNotCollide() = runTest {
        // 冒号、斜杠、空格、中文、emoji 在文件名里都是危险字符
        val keys = listOf("cache:v1:orders", "cache/v1/orders", "cache v1 orders", "缓存:订单", "a/b:c d")

        keys.forEachIndexed { i, key -> store.putString(key, "v$i") }

        keys.forEachIndexed { i, key ->
            assertEquals("v$i", store.getString(key), "key=$key 读到了别人的值")
        }
        assertEquals(keys.size, dir.listFiles()!!.count { it.name.endsWith(".txt") }, "不同 key 必须落成不同文件")
    }

    @Test
    fun longKeyFallsBackToHashedFileName() = runTest {
        val longKey = "prefix:" + "x".repeat(500)
        store.putString(longKey, "long")

        assertEquals("long", store.getString(longKey))
        val name = dir.listFiles()!!.single().name
        assertTrue(name.startsWith("h"), "超长 key 应走哈希文件名，实际 $name")
        assertTrue(name.length <= 40, "文件名不该接近系统上限，实际 ${name.length}")
    }

    @Test
    fun removeAndClear() = runTest {
        store.putString("a", "1")
        store.putString("b", "2")

        store.remove("a")
        assertNull(store.getString("a"))
        assertEquals("2", store.getString("b"))

        store.clear()
        assertNull(store.getString("b"))
        assertEquals(0, dir.listFiles()!!.size)
    }

    @Test
    fun emptyValueIsNotMissing() = runTest {
        store.putString("empty", "")

        assertEquals("", store.getString("empty"))
    }
}
