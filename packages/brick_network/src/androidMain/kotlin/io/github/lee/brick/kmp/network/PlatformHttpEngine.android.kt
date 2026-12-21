package io.github.lee.brick.kmp.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

/**
 * Android 用 OkHttp：和 JVM 桌面同一套实现，行为一致，不用维护两份引擎配置。
 *
 * 只声明工厂不声明客户端：配置（超时 / JSON / 日志 / 重试）只有 `createHttpClient()` 一份。
 */
actual val platformHttpEngine: HttpClientEngineFactory<*> get() = OkHttp
