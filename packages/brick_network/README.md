# brick_network

Ktor 封装层。只做五件事：统一客户端配置、发请求、解信封、鉴权重放、大文件传输，
把 HTTP 失败翻译成负数码。依赖 `brick_foundation` + `brick_log` + Ktor（core / content-negotiation / json），
不涉及业务。

## 文件构成

| 文件                     | 内容                                                                       |
|--------------------------|----------------------------------------------------------------------------|
| `HttpClients.kt`         | `createHttpClient()`、`HttpClientConfig.brickDefaults()`：超时 + JSON + 日志 + 重试 |
| `PlatformHttpEngine.*.kt`| 各平台默认引擎（android/jvm = OkHttp，ios = Darwin，web = Js）              |
| `ApiCall.kt`             | `requireHttpSuccess()`、`apiCall`、`apiOk`、`apiValue`                     |
| `BrickJson.kt`           | 全局 `Json` 配置、`AppException.isHttpError` / `httpStatus`、HTTP 中文文案 |
| `KtorExceptionMapper.kt` | 三种超时 → `TIMEOUT`，其余交给 `DefaultExceptionMapper`                    |
| `auth/TokenProvider.kt`  | 谁提供 / 谁刷新 token 的接口（业务侧实现，建议落 `brick_secrets`）          |
| `auth/BrickAuth.kt`      | 插件：自动带 token、401 刷新一次并重放、并发 401 只刷一次                   |
| `transfer/Transfer.kt`   | `uploadMultipart`（multipart + 进度）、`download`（流式 + 进度）            |
| `LogLevels.kt`          | `brick_log.LogLevel.toKtor()`：两套日志档位之间的唯一映射                   |

## 客户端配置

引擎由库按平台分派，业务侧只有一个入口：

```kotlin
single<HttpClient> { createHttpClient() }                    // 生产
createHttpClient(engine = MockEngine { respond(...) })       // 测试：只换引擎，配置不变
createHttpClient(logLevel = LogLevel.INFO)                   // debug 才开日志
```

| 平台                   | 引擎   | 依赖（各自 source set 的 `implementation`） |
|------------------------|--------|--------------------------------------------|
| Android / JVM 桌面     | OkHttp | `ktor-client-okhttp`                        |
| iOS（arm64 + 模拟器）  | Darwin | `ktor-client-darwin`                        |
| Web（js + wasmJs）     | Js     | `ktor-client-js`（同一个产物的两个变体）    |

```kotlin
expect val platformHttpEngine: HttpClientEngineFactory<*>

fun createHttpClient(
    engine: HttpClientEngine = platformHttpEngine.create(),
    json: Json = BrickJson,
    logLevel: LogLevel = LogLevel.NONE,
    requestTimeoutMillis: Long = 15_000L,
    connectTimeoutMillis: Long = 10_000L,
    socketTimeoutMillis: Long = 15_000L,
    maxRetries: Int = 2,
): HttpClient
```

四个刻意的默认值：

- `engine` 收的是**实例**不是工厂：测试直接把 `MockEngine` 塞进来，内容协商 / 超时 / 重试仍是生产那一套。
  需要引擎私有参数（OkHttp 连接池之类）时自己 `HttpClient(OkHttp) { brickDefaults() }`；
- `logLevel = LogLevel.NONE`：Logging 插件装上但**默认关**。日志带完整 URL / header / body，
  里面有 token，release 忘了关就是事故；
- 重试只对 `GET` / `HEAD`：这两个幂等。`POST` 超时重试可能把订单建两遍，
  所以 `retryOnServerErrors` 不开，只在网络异常时重试，按方法过滤，指数退避 2 次；
- 引擎依赖一律 `implementation`：写成 `api` 会把 Android 的 okhttp 塞进 iOS 的公共元数据。

**日志阈值要转换一次。** `AppConfig.logLevel` 给的是 `brick_log.LogLevel`（VERBOSE…NONE），
而 `createHttpClient(logLevel = ...)` 收的是 Ktor 的 `LogLevel`（ALL / HEADERS / INFO / BODY / NONE）。
两套档位不是一一对应，直译会把 `WARN` 映射成 `INFO`、线上把请求日志留着。用库里的桥：

```kotlin
createHttpClient(logLevel = config.logLevel.toKtor())   // brick_log.LogLevel -> Ktor LogLevel
BrickLog.install(platformLogger(), config.logLevel)     // 输出端和阈值各用各的类型
```

`expectSuccess = false` 是刻意的：要让 Ktor 把 4xx/5xx 正常返回给我们，
才能读出响应体里的 `msg` 并翻译成 `-HTTP 状态码`。设成 `true` 会抛 `ClientRequestException`，
拿不到后端提示语，也分不清"登录失效"和"接口不存在"。

`BrickJson`：

```kotlin
val BrickJson = Json {
    ignoreUnknownKeys = true    // 后端加字段不炸客户端
    isLenient = true
    explicitNulls = false
    coerceInputValues = true    // null 值落到有默认值的非空字段时用默认值
}
```

## 三个入口，按接口形态选

### `apiCall`：标准信封接口

```kotlin
val envelope: ApiResponse<Order> = client.apiCall<Order> {
    url("https://api.test/orders/1")
    method = HttpMethod.Get
}
// envelope.code / envelope.message / envelope.data
```

- 非 2xx → 抛 `AppException(-状态码, 后端msg ?: 中文默认文案)`
- 2xx 但空体 → `AppException(EMPTY_BODY)`
- 2xx 但结构不符（比如网关返回 HTML）→ `AppException(SERIALIZATION)`
- **业务码 != 0 不抛异常**，原样返回给调用方判断——那是"接口成功返回了失败结果"

### `apiOk`：写操作

```kotlin
client.apiOk { url(url); method = HttpMethod.Post; setBody(form) }
```

HTTP 2xx 且 `code == 0` 即成功，忽略 `data`；`204 No Content` 直接通过。
业务码非 0 抛 `AppException(code, msg)`。

### `apiValue`：裸值接口

```kotlin
val list: List<Item> = client.apiValue { url(url) }   // 第三方接口、静态 JSON、数组响应
```

不套信封，直接反序列化成 `T`。

## 为什么不用 `response.body<ApiResponse<T>>()`

Ktor 那条路在遇到 HTML 网关页或空响应体时只会抛 `NoTransformationFoundException`，
分不清"空体"还是"格式错误"，也读不到非 2xx 响应里的 `msg`。所以这里统一
`bodyAsText()` + `BrickJson.decodeFromString` 手工解码，每种失败都给一个明确的 `ErrorCode`。

代价是需要 `reified`，这也是 `brick_repo` 里不做 `NetworkRepository` 基类的原因
（`inline` 函数不能在 `protected fun <T>` 里中转，否则 `reified` 丢失）。

## KtorExceptionMapper：顺序很重要

```kotlin
object KtorExceptionMapper : ExceptionMapper {
    override fun map(t: Throwable): AppException = when (t) {
        is HttpRequestTimeoutException -> AppException(ErrorCode.TIMEOUT, msg)
        is ConnectTimeoutException     -> AppException(ErrorCode.TIMEOUT, msg)
        is SocketTimeoutException      -> AppException(ErrorCode.TIMEOUT, msg)
        else -> DefaultExceptionMapper.map(t)
    }
}
```

这三种超时**全都继承 `IOException`**。如果先交给 `DefaultExceptionMapper`，
会被 `is IOException` 分支吞成 `NETWORK(-3)`，重试策略的判断就错了。
所以必须先在这里翻译成 `TIMEOUT(-4)`。

## R8 / ProGuard

`ContentNegotiation` 的 provider 只被 `ServiceLoader` 反射加载，release 走 R8 会被裁掉，
表现是启动就抛 `ServiceConfigurationError: KotlinxSerializationExtensionProvider ... not found`。
两端 app 的 `proguard-rules.pro` 已经写了 keep（`io.ktor.serialization.kotlinx.**`、
`* implements KotlinxSerializationExtensionProvider`、`**$$serializer`、`io.ktor.client.engine.**`）。

## 错误码

| 情况                         | code                                              |
|------------------------------|---------------------------------------------------|
| 非 2xx                       | `-HTTP 状态码`（401 → `-401`），区间 `-599..-100` |
| 业务失败（2xx 但 code != 0） | 正数业务码                                        |
| 空体 / 结构不符              | `-5` / `-2`                                       |
| 超时 / 网络                  | `-4` / `-3`                                       |

便捷判断（`BrickJson.kt`）：

```kotlin
val AppException.isHttpError: Boolean      // code in -599..-100
val AppException.httpStatus: Int?          // 取回原始 HTTP 状态码，业务码返回 null
```

## 鉴权：`BrickAuth`

```kotlin
val client = createHttpClient(tokenProvider = session)   // 一行装好
```

`TokenProvider` 由业务实现（`accessToken()` / `refresh()`），插件的职责只有三件：

- 请求自动带 `Authorization: Bearer <token>`，没登录就不带；
- 401 时调一次 `refresh()`，成功后**重放原请求**（最多一次）；
- **并发 401 只刷一次**。首屏 5 个请求一起 401，如果各刷一次，后 4 次会拿旧 refresh token
  把刚拿到的新 token 顶掉，用户直接被踢下线。实现是 `Mutex` + "进锁后再看一眼 token 是否已变"：
  第一个真的刷，后面的直接重放。

两个只能靠约定、插件管不到的坑：

- `refresh()` 必须用**不带** `BrickAuth` 的客户端，否则刷新请求 401 会再触发刷新，绕成死循环；
- 拿到的 token 会自动登记进 `BrickLog`，日志里不会出现原文。

## 上传与下载

```kotlin
// 上传：multipart + 进度
val body = client.uploadMultipart(
    url = "$base/upload",
    formData = formData {
        append("file", bytes, Headers.build {
            append(HttpHeaders.ContentDisposition, "filename=\"a.png\"")
        })
    },
) { p -> progress = p.fraction }

// 下载：流式，边收边落盘
client.download(url = "$base/pkg.bin", sink = { buffer, length ->
    fileSink.write(buffer, 0, length)
}) { p -> progress = p.fraction }
```

- 上传收 `PartData` 而不是 `File`：common 没有文件抽象，各端手里是 ByteArray / 平台文件 / NSData；
- 下载收 `sink` 而不是返回 `ByteArray`：300MB 的离线包读进内存就是 OOM；也不在这里建文件，
  落盘交给调用方；
- `TransferProgress.total` 可能是 `null`（服务端没给 `Content-Length`），此时 `fraction` 也是 `null`——
  进度条该做"已传多少"的动画，而不是硬编 0 让人以为卡死。

## 测试

```bash
./gradlew :brick_network:jvmTest
```

21 个用例，全部用 `MockEngine`，不需要真网络：信封解码、业务码不抛异常、
`-401` 负数码、后端 `msg` 优先、HTML 网关页、空体、缺 `code` 字段、
`apiOk` 的 204 / 业务码拒绝 / 非 JSON、`apiValue` 裸数组 / 空体、503 文案兜底；
鉴权 4 个（自动带 token、401 刷新后重放、并发 5 个 401 只刷一次、刷新失败原样返回 401）；
传输 3 个（分块下载 + 进度到 100%、非 2xx 抛 `AppException`、multipart 上传取回响应体）。
