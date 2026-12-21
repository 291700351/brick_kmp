package io.github.lee.brick.kmp.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.HttpMethod
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * 各平台的默认引擎：Android / JVM 是 OkHttp，iOS 是 Darwin，Web（js + wasmJs）是 Js。
 *
 * 引擎是平台专属实现，**只能在平台源集里声明**，所以这里是 `expect`；
 * common 只认这个工厂，业务代码永远写 `createHttpClient()`，不需要知道自己在哪一端跑。
 */
expect val platformHttpEngine: HttpClientEngineFactory<*>

/**
 * 建一个带全套默认配置的客户端——五个平台一个入口。
 *
 * ```kotlin
 * single<HttpClient> { createHttpClient() }                       // 生产
 * createHttpClient(engine = MockEngine { respond(...) })          // 测试：换引擎不换配置
 * createHttpClient(logLevel = LogLevel.INFO)                      // debug 才开日志
 * ```
 *
 * `engine` 是**实例**而不是工厂，是为了测试能直接把 `MockEngine` 塞进来；
 * 需要引擎私有参数（比如 OkHttp 的连接池）时，自己 `HttpClient(OkHttp) { brickDefaults() }`。
 */
fun createHttpClient(
    engine: HttpClientEngine = platformHttpEngine.create(),
    json: Json = BrickJson,
    logLevel: LogLevel = LogLevel.NONE,
    requestTimeoutMillis: Long = 15_000L,
    connectTimeoutMillis: Long = 10_000L,
    socketTimeoutMillis: Long = 15_000L,
    maxRetries: Int = 2,
): HttpClient = HttpClient(engine) {
    brickDefaults(
        json = json,
        requestTimeoutMillis = requestTimeoutMillis,
        connectTimeoutMillis = connectTimeoutMillis,
        socketTimeoutMillis = socketTimeoutMillis,
        logLevel = logLevel,
        maxRetries = maxRetries,
    )
}

/**
 * 统一客户端配置，引擎自选：
 *     HttpClient(Darwin) { brickDefaults() }
 *
 * 三个刻意的默认值：
 *
 * - `expectSuccess = false`：4xx/5xx 要当正常响应读出来，才能拿后端 `msg` 翻译成负数码，
 *   抛异常会把响应体一起吞掉；
 * - `logLevel = LogLevel.NONE`：Logging 插件默认装上但**关着**。日志会打印完整 URL、header 和 body，
 *   里面可能有 token；release 忘了关就是事故，所以默认关、debug 显式传 `LogLevel.INFO`；
 * - 只对 `GET` / `HEAD` 重试：这两个是幂等的。`POST` 超时重试可能把订单创建两遍，
 *   所以 `retryOnServerErrors` 不开，只在网络异常时重试，且由方法决定要不要重试。
 */
fun HttpClientConfig<*>.brickDefaults(
    json: Json = BrickJson,
    requestTimeoutMillis: Long = 15_000L,
    connectTimeoutMillis: Long = 10_000L,
    socketTimeoutMillis: Long = 15_000L,
    logLevel: LogLevel = LogLevel.NONE,
    maxRetries: Int = 2,
) {
    expectSuccess = false
    install(ContentNegotiation) {
        json(json)
    }
    install(HttpTimeout) {
        this.requestTimeoutMillis = requestTimeoutMillis
        this.connectTimeoutMillis = connectTimeoutMillis
        this.socketTimeoutMillis = socketTimeoutMillis
    }
    install(Logging) {
        level = logLevel
    }
    install(HttpRequestRetry) {
        retryOnExceptionIf(maxRetries) { request, _ ->
            request.method == HttpMethod.Get || request.method == HttpMethod.Head
        }
        // 指数退避：第 1 次 ~1s、第 2 次 ~2s，抖动由库内部加，避免一群客户端同时重试打崩后端
        exponentialDelay(base = 2.0, maxDelayMs = 4_000)
    }
}
