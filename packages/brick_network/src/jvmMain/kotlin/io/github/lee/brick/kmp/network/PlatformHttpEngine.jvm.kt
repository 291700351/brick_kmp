package io.github.lee.brick.kmp.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

/**
 * 桌面（JVM）用 OkHttp：CIO 的线程模型没必要，OkHttp 的连接池成熟且和 Android 一致。
 *
 * 只声明工厂不声明客户端：配置（超时 / JSON / 日志 / 重试）只有 `createHttpClient()` 一份。
 */
actual val platformHttpEngine: HttpClientEngineFactory<*> get() = OkHttp
