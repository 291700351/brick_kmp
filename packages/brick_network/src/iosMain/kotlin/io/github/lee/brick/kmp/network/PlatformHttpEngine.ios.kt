package io.github.lee.brick.kmp.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

/**
 * iOS 只有 Darwin 引擎：走 NSURLSession，系统代理、证书链、蜂窝网络策略都由系统管。
 *
 * 只声明工厂不声明客户端：配置（超时 / JSON / 日志 / 重试）只有 `createHttpClient()` 一份。
 */
actual val platformHttpEngine: HttpClientEngineFactory<*> get() = Darwin
