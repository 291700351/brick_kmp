package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.config.BuildInfo

/**
 * Web（wasmJs）：没有安全存储，用 [InMemorySecretStore] 顶上——刷新页面登录态就没了。
 *
 * 这不是偷懒：浏览器里能持久化的地方都是明文（localStorage / IndexedDB / cookie），
 * 把 token 放进去比"每次刷新重新登录"更不安全。真要做 Web 持久登录，走 HttpOnly cookie 由后端发。
 */
actual fun platformDefaults(): PlatformDefaults = PlatformDefaults(
    secretStore = InMemorySecretStore(),
    buildInfo = BuildInfo(versionName = "0.1.0-demo", versionCode = 1L, isDebug = true),
)
