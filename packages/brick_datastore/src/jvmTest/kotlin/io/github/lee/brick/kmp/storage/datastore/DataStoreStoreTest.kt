package io.github.lee.brick.kmp.storage.datastore

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataStoreStoreTest {

    private val dir: String = File(System.getProperty("java.io.tmpdir"), "brick-ds-" + UUID.randomUUID()).absolutePath
    // 真实 IO 作用域：DataStore 的写入跑在自己的作用域上，塞进 TestScope 的虚拟调度器会互相等死
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = createJvmDataStore(dir, scope = scope)

    @AfterTest
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `KeyValueStore 语义和内存实现一致`() = runTest {
        val store = DataStoreStore(dataStore)
        assertNull(store.getString("token"))
        store.putString("token", "abc")
        assertEquals("abc", store.getString("token"))
        store.putString("token", "def")
        assertEquals("def", store.getString("token"))
        store.remove("token")
        assertNull(store.getString("token"))
        store.putString("a", "1")
        store.putString("b", "2")
        store.clear()
        assertNull(store.getString("a"))
        assertNull(store.getString("b"))
    }

    @Test
    fun `偏好类型化读写带默认值`() = runTest {
        val prefs = BrickPreferences(dataStore)
        prefs.putInt("count", 7)
        prefs.putBoolean("dark", true)
        prefs.putString("name", "brick")
        assertEquals(7, prefs.observeInt("count").first())
        assertTrue(prefs.observeBoolean("dark").first())
        assertEquals("brick", prefs.observeString("name").first())
        // 没写过的 key 返回默认值，而不是 null
        assertEquals(42, prefs.observeInt("missing", 42).first())
    }

    @Test
    fun `Flow 能收到后续修改`() = runTest {
        val prefs = BrickPreferences(dataStore)
        prefs.putString("lang", "zh")
        assertEquals("zh", prefs.observeString("lang").first())
        prefs.putString("lang", "en")
        assertEquals("en", prefs.observeString("lang").first())
    }

    @Test
    fun `文件确实落盘`() = runTest {
        DataStoreStore(dataStore).putString("k", "v")
        val file = File(dir, "settings.preferences_pb")
        assertTrue(file.exists(), "文件没落盘：${file.absolutePath}")
        assertTrue(file.length() > 0)
    }
}
