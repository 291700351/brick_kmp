package io.github.lee.brick.kmp.network

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.js.Js

/**
 * Web（js + wasmJs）用 Js 引擎：底层是 fetch，浏览器自己处理 CORS 和缓存。
 *
 * 只声明工厂不声明客户端：配置（超时 / JSON / 日志 / 重试）只有 `createHttpClient()` 一份。
 */
actual val platformHttpEngine: HttpClientEngineFactory<*> get() = Js
