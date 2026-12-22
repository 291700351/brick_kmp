package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.Logger
import io.github.lee.brick.kmp.log.d
import io.github.lee.brick.kmp.network.auth.BrickAuth
import io.github.lee.brick.kmp.network.auth.TokenProvider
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
 * createHttpClient(tokenProvider = session)                       // 装 BrickAuth：带 token + 401 刷新重放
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
    tokenProvider: TokenProvider? = null,
    logger: Logger = BrickLog,
): HttpClient = HttpClient(engine) {
    brickDefaults(
        json = json,
        requestTimeoutMillis = requestTimeoutMillis,
        connectTimeoutMillis = connectTimeoutMillis,
        socketTimeoutMillis = socketTimeoutMillis,
        logLevel = logLevel,
        maxRetries = maxRetries,
        tokenProvider = tokenProvider,
        logger = logger,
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
 *
 * 另外两件容易忘的事在这里一次性做掉：Ktor 自己的日志（URL / header / body）转给 [logger]，
 * 而不是直接打到 stdout——这样它也会走脱敏；`tokenProvider` 不为空时装 [BrickAuth]。
 */
fun HttpClientConfig<*>.brickDefaults(
    json: Json = BrickJson,
    requestTimeoutMillis: Long = 15_000L,
    connectTimeoutMillis: Long = 10_000L,
    socketTimeoutMillis: Long = 15_000L,
    logLevel: LogLevel = LogLevel.NONE,
    maxRetries: Int = 2,
    tokenProvider: TokenProvider? = null,
    logger: Logger = BrickLog,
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
        // 不接管的话 Ktor 自己 println：token、body 明文进 stdout，脱敏全白做
        this.logger = KtorLogAdapter(logger)
    }
    if (tokenProvider != null) {
        install(BrickAuth) {
            this.tokenProvider = tokenProvider
        }
    }
    install(HttpRequestRetry) {
        retryOnExceptionIf(maxRetries) { request, _ ->
            request.method == HttpMethod.Get || request.method == HttpMethod.Head
        }
        // 必须显式关掉：只配 `retryOnExceptionIf` 时 5xx 也会被重试（实测 3 次请求），
        // 与"5xx 是后端确定性失败、重试只会多打两遍服务器"的约定冲突。
        // 关掉之后：网络异常仍按 maxRetries 重试，5xx / 4xx 一次就返回。
        retryOnServerErrors(0)
        // 指数退避：第 1 次 ~1s、第 2 次 ~2s，抖动由库内部加，避免一群客户端同时重试打崩后端
        exponentialDelay(base = 2.0, maxDelayMs = 4_000)
    }
}

/**
 * Ktor Logging 的输出适配到本项目的 [Logger]。
 *
 * 依赖注入的是"输出端"，不是 level：level 仍然由 [brickDefaults] 的 `logLevel` 控制，
 * 默认 `NONE`——日志会把完整 URL、header、body 打出来，里面可能有 token，release 忘了关就是事故。
 */
private class KtorLogAdapter(
    private val logger: Logger,
) : io.ktor.client.plugins.logging.Logger {

    override fun log(message: String) {
        logger.d("Ktor", message)
    }
}
