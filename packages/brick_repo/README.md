# brick_repo

Repository 层：把"一次接口调用"变成 `ResultStatus`，并在这一层集中处理**重试、缓存、并发合并、分页**。
依赖 `brick_foundation` + `kotlinx-coroutines`，**不依赖 Ktor**（网络细节由 `brick_network` 提供）。

## 文件构成

| 文件                 | 内容                                                                       |
|----------------------|----------------------------------------------------------------------------|
| `Repository.kt`      | 抽象基类：`request` / `requestValue` / `requestStatus` / `cacheThenRemote` |
| `SafeCall.kt`        | `safeCall` / `safeCallValue` / `safeCallUnit`（无状态函数版）              |
| `RetryPolicy.kt`     | 指数退避策略 + `retrying`                                                  |
| `CacheThenRemote.kt` | SWR：缓存优先 + 远端刷新                                                   |
| `SingleFlight.kt`    | 同 key 并发只执行一次                                                      |
| `Page.kt`            | 中性分页载体 + `mapItems` / `append`                                       |

## 基本写法

```kotlin
class OrderRepo(private val client: HttpClient) :
    Repository(KtorExceptionMapper, RetryPolicy(maxAttempts = 3)) {

    suspend fun detail(id: Long): ResultStatus<Order> =
        request { client.apiCall<Order> { url("/orders/$id") } }

    suspend fun submit(form: Form): ResultStatus<Unit> =
        requestValue { client.apiOk { req } }   // 写操作记得把 retryPolicy 设为 null
}
```

三种出口按接口形态选：

| 方法                | 用于                             | 成功时                                    |
|---------------------|----------------------------------|-------------------------------------------|
| `request { }`       | 有信封的接口（`ApiResponse<T>`） | `Success(data)`，`isEmpty` 命中则 `Empty` |
| `requestValue { }`  | 裸值接口（第三方、老接口）       | `Success(value)`                          |
| `requestStatus { }` | 已经返回 `ResultStatus` 的调用   | 原样透传，只补重试                        |

## 重试

```kotlin
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 300L,
    val backoffFactor: Double = 2.0,
    val maxDelayMillis: Long = 3_000L,
    val retryWhen: (AppException) -> Boolean = { it.code == NETWORK || it.code == TIMEOUT },
)
```

- 默认只重试 `NETWORK(-3)`、`TIMEOUT(-4)`。401 / 404 / 业务码重试只会让用户多等几秒、多打三次服务器。
- 间隔是真的 `delay`：300ms → 600ms → 1200ms（上限 `maxDelayMillis`）。
  **不要把这行 `delay` 注释掉**，否则退化成几毫秒内的三次连发，对已经过载的服务器更糟。
- 写操作、幂等性没保证的接口，`retryPolicy` 传 `null`。

## 缓存优先 + 远端刷新（SWR）

```kotlin
fun list(): Flow<ResultStatus<List<Order>>> = cacheThenRemote(
    fromCache = { db.orders() },
    fromRemote = { client.apiCall { url("/orders") } },
    writeCache = { db.saveOrders(it) },
    isEmpty = { it.isEmpty() },
)
```

发射序列：

```
Loading → Success(缓存) → Success(远端新数据)
                       ↘ Success(缓存, warning = 远端错误)
```

核心语义：**远端失败绝不抹掉已经展示的数据。**

| 情况             | 发射                                                        |
|------------------|-------------------------------------------------------------|
| 有缓存，远端成功 | `Loading`、`Success(缓存)`、`Success(新数据)`               |
| 有缓存，远端失败 | `Loading`、`Success(缓存)`、`Success(缓存, warning = 错误)` |
| 无缓存，远端成功 | `Loading`、`Success(新数据)`                                |
| 无缓存，远端失败 | `Loading`、`Failure(错误)`                                  |

副作用一律降级：读缓存抛异常 → 当作没缓存；写缓存抛异常 → 忽略，不影响本次结果。

## SingleFlight

```kotlin
private val sf = SingleFlight()
suspend fun profile(id: Long) = sf.run("profile:$id") { api.profile(id) }
```

首页多张卡片订阅同一接口、按钮连点、下拉刷新和自动刷新撞在一起时，只真正发一次请求。
不持有 `CoroutineScope`；发起方被取消时会 `completeExceptionally` 把取消传给跟随者，
不会留下永久挂起的 `await()`。

**不适用**：参数不同的请求（key 要把参数编进去）、写操作。

## 分页

```kotlin
data class Page<out T>(val items: List<T>, val nextCursor: String? = null) {
    val hasMore: Boolean
    val isEmpty: Boolean
}
```

不引 Paging3：它在 KMP 各平台支持不齐，且把加载状态、缓存、重试全塞进库内部，
会和 `ResultStatus` 这套语义打架。加载更多就是 `oldPage.append(newPage)`。

## 关于 `NetworkRepository`

**没有这个类，是刻意的。** `HttpClient.apiCall` 是 `inline reified` 函数，
一旦包进 `Repository` 的 `protected fun <T>` 里中转，`reified` 就丢了，泛型反序列化会失败。
所以网络调用写在具体 Repo 方法里，`Repository` 只负责收敛结果和重试：

```kotlin
suspend fun detail(id: Long) = request { client.apiCall<Order> { req } }  // ✅
```

## 测试

```bash
./gradlew :brick_repo:jvmTest
```

共 33 个用例：`SafeCall`(7)、`RetryPolicy`(6)、`CacheThenRemote`(7)、`SingleFlight`(4)、
`Page`(3)、`Repository`(6)，另有 4 个 `NetworkRepository` 联动用例验证
"传输层错误码 / 重试策略 / ResultStatus 收敛"三层拼起来的行为。
