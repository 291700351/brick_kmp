package io.github.lee.brick.kmp.storage

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Serializable
private data class Item(val id: Int, val name: String)

class JsonCacheTest {

    private var now = 1_000_000L

    private fun cache(
        store: KeyValueStore,
        ttl: Long = DEFAULT_TTL,
        key: String = "item",
    ) = JsonCache(store, Item.serializer(), key, ttl, clock = { now })

    @Test
    fun read_returnsNullWhenNothingWritten() = runTest {
        assertNull(cache(FakeKeyValueStore()).read())
    }

    @Test
    fun writeThenRead_roundTrips() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store)

        c.write(Item(1, "lee"))

        assertEquals(Item(1, "lee"), c.read())
    }

    @Test
    fun storedValue_isEnvelopeWithVersionAndTimestamp() = runTest {
        val store = FakeKeyValueStore()
        cache(store).write(Item(7, "x"))

        val raw = store.raw("item")!!
        assertEquals(true, raw.contains("\"v\":1"))
        assertEquals(true, raw.contains("\"at\":$now"))
        assertEquals(true, raw.contains("\"data\""))
    }

    @Test
    fun read_returnsNullAfterTtlExpires() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store, ttl = 1_000)
        c.write(Item(1, "lee"))

        now += 999
        assertEquals(Item(1, "lee"), c.read(), "还差 1ms 不该过期")

        now += 1
        assertNull(c.read(), "到点即过期")
    }

    @Test
    fun read_neverExpiresWithMaxTtl() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store, ttl = Long.MAX_VALUE)
        c.write(Item(1, "lee"))

        now += 365L * 24 * 60 * 60 * 1000

        assertEquals(Item(1, "lee"), c.read())
    }

    @Test
    fun read_treatsCorruptedJsonAsMiss() = runTest {
        val store = FakeKeyValueStore()
        store.putString("item", "{not json")

        assertNull(cache(store).read())
    }

    @Test
    fun read_treatsSchemaVersionMismatchAsMiss() = runTest {
        val store = FakeKeyValueStore()
        store.putString("item", """{"v":99,"at":$now,"data":{"id":1,"name":"old"}}""")

        assertNull(cache(store).read(), "结构变更后旧缓存应当自然失效")
    }

    @Test
    fun read_treatsClockRollbackAsExpired() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store, ttl = 1_000)
        c.write(Item(1, "lee"))

        now -= 10_000 // 用户把系统时间改早了

        assertNull(c.read())
    }

    @Test
    fun write_failuresAreSwallowed() = runTest {
        val store = FakeKeyValueStore().apply { failOnWrite = true }
        val c = cache(store)

        c.write(Item(1, "lee")) // 不该抛

        assertNull(c.read())
    }

    @Test
    fun read_failuresAreSwallowed() = runTest {
        val store = FakeKeyValueStore().apply { failOnRead = true }

        assertNull(cache(store).read())
    }

    @Test
    fun invalidate_removesEntry() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store)
        c.write(Item(1, "lee"))

        c.invalidate()

        assertNull(c.read())
        assertNull(store.raw("item"))
    }

    @Test
    fun write_overwritesPreviousValue() = runTest {
        val store = FakeKeyValueStore()
        val c = cache(store)
        c.write(Item(1, "old"))
        c.write(Item(2, "new"))

        assertEquals(Item(2, "new"), c.read())
    }

    @Test
    fun nonPositiveTtl_isRejected() {
        val e = assertFailsWith<IllegalArgumentException> { cache(FakeKeyValueStore(), ttl = 0) }
        assertEquals(true, e.message!!.contains("ttlMillis"))
    }

    @Test
    fun blankKey_isRejected() {
        assertFailsWith<IllegalArgumentException> { cache(FakeKeyValueStore(), key = " ") }
    }
}
