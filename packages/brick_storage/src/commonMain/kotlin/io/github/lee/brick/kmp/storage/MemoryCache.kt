package io.github.lee.brick.kmp.storage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 进程内 LRU 缓存，用来挡在 [JsonCache] 前面，省掉同一页面反复 JSON 解析。
 *
 * 不做 TTL：进程内数据本身就活不过冷启动，加了 TTL 反而要多维护一套时钟。
 * 需要过期语义就用 [JsonCache]。
 *
 * 内部用 [Mutex] 保护，挂起前后都不会读到半更新的 map；
 * 失效算法是"访问即续命"的 LRU，配合 [maxSize] 淘汰最久未使用的条目。
 */
class MemoryCache<K, V>(private val maxSize: Int = 64) {

    init {
        require(maxSize > 0) { "maxSize 必须大于 0，当前 $maxSize" }
    }

    private val mutex = Mutex()
    private val map = LinkedHashMap<K, V>()

    suspend fun get(key: K): V? = mutex.withLock {
        val value = map.remove(key) ?: return@withLock null
        map[key] = value // 重新插到尾部 = 标记为最近使用
        value
    }

    suspend fun put(key: K, value: V) = mutex.withLock {
        map.remove(key)
        map[key] = value
        while (map.size > maxSize) {
            val eldest = map.keys.first()
            map.remove(eldest)
        }
    }

    /** 命中直接返回，未命中执行 [block] 并写入。并发同一 key 时可能执行多次，不保证单飞。 */
    suspend fun getOrPut(key: K, block: suspend () -> V): V {
        get(key)?.let { return it }
        val value = block()
        put(key, value)
        return value
    }

    suspend fun remove(key: K) = mutex.withLock { map.remove(key); Unit }

    suspend fun clear() = mutex.withLock { map.clear() }

    suspend fun size(): Int = mutex.withLock { map.size }
}
