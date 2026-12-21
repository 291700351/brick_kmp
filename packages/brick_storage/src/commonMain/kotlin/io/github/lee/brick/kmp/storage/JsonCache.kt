package io.github.lee.brick.kmp.storage

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * 带 TTL 的 JSON 缓存，直接喂给 `brick_repo` 的 `cacheThenRemote`：
 *
 * ```kotlin
 * val cache = JsonCache(store = FileStore(File(cacheDir, "brick")), OrderList.serializer(), key = "orders")
 *
 * cacheThenRemote(
 *     fromCache = { cache.read() },
 *     fromRemote = { client.apiCall { url("/orders") } },
 *     writeCache = { cache.write(it) },
 * )
 * ```
 *
 * 存进去的是带时间戳的信封，不是一个裸值：
 *
 * ```json
 * {"v":1,"at":1735689600000,"data":{}}
 * ```
 *
 * `v` 是 schema 版本，用来在结构变更后让旧数据自然失效（不用写迁移代码，缓存本来可以丢）。
 *
 * **TTL 语义：过期即当没有缓存，`read()` 返回 null。** 想要"永不过期"用
 * `Long.MAX_VALUE`，不要用 0 或负数（会在构造时被 require 拦下）。
 * 这样 `ResultStatus` 的状态判定只有一条线：有数据 / 没数据。
 *
 * 所有失败都静默降级：读到损坏 JSON、版本不符、读盘异常，一律返回 null 当作没缓存，
 * 绝不因为缓存问题让主流程失败。
 */
class JsonCache<T>(
    private val store: KeyValueStore,
    private val serializer: KSerializer<T>,
    private val key: String,
    private val ttlMillis: Long = DEFAULT_TTL,
    private val json: Json = defaultJson(),
    private val clock: () -> Long = { nowMillis() },
) {

    init {
        require(ttlMillis > 0) { "ttlMillis 必须大于 0，永不过期请用 Long.MAX_VALUE，当前 $ttlMillis" }
        require(key.isNotBlank()) { "缓存 key 不能为空" }
    }

    /** 命中且未过期返回值，其余情况（未写入、过期、损坏、版本不符）一律 null。 */
    suspend fun read(): T? {
        val raw = runCatching { store.getString(key) }.getOrNull() ?: return null
        val entry = runCatching { json.decodeFromString(CacheEntry.serializer(serializer), raw) }
            .getOrNull() ?: return null

        if (entry.v != SCHEMA_VERSION) return null
        if (isExpired(entry.at)) return null
        return entry.data
    }

    /** 写入并打上当前时间戳；写失败静默忽略（缓存写不进去不该影响主流程）。 */
    suspend fun write(value: T) {
        val entry = CacheEntry(v = SCHEMA_VERSION, at = clock(), data = value)
        val raw = runCatching { json.encodeToString(CacheEntry.serializer(serializer), entry) }
            .getOrNull() ?: return
        // 不写 runCatching：它的 Result 在语句位置会被报"未使用返回值"，而这个 Result 本来就要丢。
        // 取消要原样抛出，否则会把协程取消吞在这层「尽力而为」里。
        try {
            store.putString(key, raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 缓存写不进去（磁盘满、权限、序列化）不该影响主流程
        }
    }

    /** 手动失效（退出登录、删除后清列表）。 */
    suspend fun invalidate() {
        try {
            store.remove(key)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // 删不掉也不该让调用方失败：下次 read 仍会按 TTL 判断
        }
    }

    private fun isExpired(at: Long): Boolean {
        if (ttlMillis == Long.MAX_VALUE) return false
        // 时钟回拨（用户手动改时间）当作过期，避免把"未来写入的数据"当永久有效
        val age = clock() - at
        return age !in 0..<ttlMillis
    }

    private companion object {
        /** 结构变更时 +1，旧缓存自然失效。 */
        const val SCHEMA_VERSION = 1
    }
}

/** 默认 TTL：5 分钟。列表类数据够"返回上一页不白屏"。 */
const val DEFAULT_TTL: Long = 5 * 60 * 1000L

@Serializable
private data class CacheEntry<T>(
    val v: Int,
    val at: Long,
    val data: T,
)

internal fun defaultJson(): Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
