package io.github.lee.kmp.apps.brick.di

import io.github.lee.brick.kmp.network.auth.TokenProvider
import io.github.lee.brick.kmp.network.brickDefaults
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.plugins.logging.LogLevel

/**
 * 演示用的 HttpClient：MockEngine + [DemoBackend]。
 *
 * 同一个工厂要建**两个**客户端，靠 [tokenProvider] 区分：
 * - `tokenProvider = null`：登录 / 刷新用的裸客户端（不能装 `BrickAuth`）；
 * - `tokenProvider = session`：业务客户端，自动带 `Authorization`，401 刷新一次并重放。
 *
 * 两个客户端共用同一个 [backend]，所以"登录拿到的 token"对业务客户端立刻生效。
 * 换真后端时删掉这个文件，`appModule` 改用 `createHttpClient(...)`。
 *
 * [logLevel] 由 `AppConfig` 按环境给：调试包才打请求日志，线上关掉（日志里有 URL 和响应体）。
 */
internal fun createMockClient(
    backend: DemoBackend,
    logLevel: LogLevel = LogLevel.INFO,
    tokenProvider: TokenProvider? = null,
): HttpClient = HttpClient(MockEngine) {
    // ContentNegotiation + 超时 + 重试，与真网络走同一套配置
    brickDefaults(logLevel = logLevel, tokenProvider = tokenProvider)
    engine {
        addHandler { request -> backend.handle(this, request) }
    }
}
