package io.github.lee.kmp.apps.brick.auth

import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * 本 feature 的依赖图：只声明"我要什么"，不创建 [io.ktor.client.HttpClient]。
 *
 * 依赖链：`LoginViewModel <- AuthRepository <- AuthApi <- HttpClient（登录用无 BrickAuth 的，业务用带 token 的）`
 *
 * 两个客户端的分工由 app 侧装配（`appModule`），这里只按 qualifier 取：
 * - [AUTH_RAW_CLIENT]：登录 / 刷新专用，**不能**装 `BrickAuth`，否则刷新请求 401 会再触发刷新；
 * - 无限定符的 `HttpClient`：正常业务客户端，`/auth/me` 走它。
 *
 * 常量本身在 `AuthClients.kt`。
 */
val authModule = module {

    single {
        AuthApi(
            authClient = get(named(AUTH_RAW_CLIENT)),
            apiClient = get(),
            config = get(),
        )
    }

    single { AuthRepository(get()) }

    viewModelOf(::LoginViewModel)
}
