# brick_storage

存储层：跨平台 KV 底座 + 带 TTL 的 JSON 缓存 + 进程内 LRU。
给 `brick_repo` 的 `cacheThenRemote` 提供能直接用的 `fromCache` / `writeCache` 实现。

**刻意不依赖 `brick_foundation`**：存储不需要认识 `ResultStatus` 和错误码，保持独立可复用。
只依赖 `kotlinx-serialization` + `kotlinx-coroutines`，Web 端额外依赖 `kotlinx-browser`。

## 文件构成

| 文件                        | 内容                                          |
|-----------------------------|-----------------------------------------------|
| `KeyValueStore.kt`          | 平台 KV 接口（只存字符串）+ `contains()`      |
| `JsonCache.kt`              | 带 TTL 的 JSON 缓存，存 `{v,at,data}` 信封    |
| `MemoryCache.kt`            | 进程内 LRU，挡在 `JsonCache` 前面省掉重复解析 |
| `SharedPreferencesStore.kt` | Android                                       |
| `FileStore.kt`              | JVM（桌面 / 服务端）                          |
| `UserDefaultsStore.kt`      | iOS                                           |
| `LocalStorageStore.kt`      | Web（js + wasmJs 共用）                       |

## 平台实现

各平台实现都由 App 自己构造——构造参数带平台概念，没法在 common 里 `expect` 出一个统一工厂：

```kotlin
// Android
val store = SharedPreferencesStore(context, "brick_cache")

// Desktop / Server
val store = FileStore(File(cacheDir, "brick"))

// iOS
val store = UserDefaultsStore()            // 或 UserDefaultsStore(suiteName = "group.xxx")

// Web
val store = LocalStorageStore(prefix = "brick:")
```

| 实现                     | 落盘形态                            | 容量与注意                                                              |
|--------------------------|-------------------------------------|-------------------------------------------------------------------------|
| `SharedPreferencesStore` | XML，按文件名隔离命名空间           | `apply()` 异步落盘，同进程 read-after-write 一致                        |
| `FileStore`              | 一 key 一文件，UTF-8 文本，原子替换 | 无 8KB 限制（比 `java.util.prefs` 强）；key 转义成文件名，超长走 sha256 |
| `UserDefaultsStore`      | plist                               | 系统异步落盘，强杀可能丢最后几次写；缓存可接受                          |
| `LocalStorageStore`      | 浏览器 localStorage                 | 同步 API、几 MB、整域共享（`clear()` 只删本前缀）                       |

`clear()` 的语义统一为**只清本 store 的命名空间**：SharedPreferences 是一个文件、
FileStore 是一个目录、UserDefaults 传了 `suiteName` 就是那个域、localStorage 靠前缀遍历。

## JsonCache：给 cacheThenRemote 用

```kotlin
val cache = JsonCache(
    store = FileStore(File(cacheDir, "brick")),
    serializer = OrderList.serializer(),
    key = "orders",
    ttlMillis = 5 * 60_000,
)

fun orders(): Flow<ResultStatus<List<Order>>> = repo.cacheThenRemote(
    fromCache = { cache.read() },
    fromRemote = { client.apiCall<List<Order>> { url("/orders") } },
    writeCache = { cache.write(it) },
)
```

存进去的不是裸值，是带时间戳的信封：

```json
{"v":1,"at":1735689600000,"data":{}}
```

- `v` 是 schema 版本。结构变更时把它 +1，旧缓存自然失效，不用写迁移代码（缓存本来可以丢）。
- `at` 是写入时刻，`read()` 用它判断 TTL。

### TTL 语义：过期即当没有缓存

`read()` 在过期时返回 `null`，不会返回"过期但可用"的数据。

这样 `ResultStatus` 的判定只有一条线（有数据 / 没数据），UI 不用区分"数据是新的还是旧的"。
想要永久有效就传 `Long.MAX_VALUE`，不要传 0 或负数（构造时 `require` 会拦下）。

时钟回拨（用户把系统时间改早）也归为过期，否则"未来写入的数据"会永远有效。

### 所有失败都静默降级

读到损坏 JSON、版本不符、读盘抛异常 → 一律当作没缓存返回 `null`；
写失败直接忽略。**缓存问题绝不能让主流程失败**——这是缓存和业务的边界。

## MemoryCache

```kotlin
val memory = MemoryCache<String, List<Order>>(maxSize = 16)
val list = memory.getOrPut("orders") { cache.read() ?: emptyList() }
```

进程内 LRU，访问即续命，超过 `maxSize` 淘汰最久未用的。
刻意不做 TTL：进程内数据活不过冷启动，加 TTL 只会多维护一套时钟。
内部用 `Mutex` 保护，`getOrPut` 不保证单飞（并发同一 key 可能执行多次，要单飞用 `SingleFlight`）。

## 踩坑记录

**Web 端别用 `kotlin-wrappers` 的 `kotlin-browser`。** 那个包只有 Web IDL 类型声明
（`web.dom.*`、`web.storage.Storage`），**没有 `localStorage` 访问器**，
`window.localStorage` 编译不过。要用 `org.jetbrains.kotlinx:kotlinx-browser`：

```toml
kotlinx-browser = { module = "org.jetbrains.kotlinx:kotlinx-browser", version = "0.6.1" }
```

```kotlin
import kotlinx.browser.localStorage   // external val localStorage: Storage
```

**`localStorage` 是整个域共享的**，直接 `clear()` 会把别的功能的数据一起清掉，所以本实现只删 `prefix` 前缀的 key。

**`FileStore` 的 key 不能直接当文件名**：`:` `/` 空格 中文 emoji 都是危险字符。
实现里用 `%XX` 转义，超过 100 字符改用 sha256 前 32 位，规避文件名长度上限。

## 测试

```bash
./gradlew :brick_storage:jvmTest
```

27 个用例：

- `JsonCacheTest`(14)：往返、信封格式、TTL 边界（差 1ms 不过期）、`Long.MAX_VALUE` 永不过期、
  损坏 JSON、schema 版本不符、时钟回拨、读写失败静默、`invalidate`、覆盖写、非法 TTL / 空 key
- `MemoryCacheTest`(7)：LRU 淘汰、访问续命、覆盖续命、`getOrPut` 只算一次、`remove`/`clear`
- `FileStoreTest`(6)：真磁盘往返、原子替换不留临时文件、危险字符 key 不撞名、超长 key 走哈希、`clear`

android / ios 的 `actual` 在 Linux 上无法编译，需要本机 sync 一次。

## 已知限制：JsonCache 没有容量上限

`JsonCache` 只有 TTL，没有条数/字节上限，也没有淘汰。**TTL 只保证"读到的数据不旧"，不保证"占用的空间不涨"**：
过期条目只有被读到才会清掉，没人读就一直躺在磁盘上。

实际影响取决于你建多少个实例：

- **静态 key（推荐）**：`JsonCache(store, serializer, key = "orders")`，实例数等于业务里写死的缓存名，通常十几个，上限天然有界
- **动态 key（危险）**：`key = "order_$id"`，每来一条数据就多一个 key，长期运行磁盘持续增长且永不回收

需要按 id 缓存，用 `MemoryCache`（有 LRU 容量），或者自己按业务维度维护清理。
`--prune` 之类的批量清理需要一个能枚举 key 的 `KeyValueStore`，当前接口没有 `keys()`，是有意留的坑：
四个平台枚举 key 的成本和行为差异很大（`NSUserDefaults` 全量字典、`localStorage` 全量遍历），
真要做批量淘汰时再加一个独立的接口，别把 `keys()` 塞进 `KeyValueStore`。
