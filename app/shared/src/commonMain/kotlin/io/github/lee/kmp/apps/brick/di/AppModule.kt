package io.github.lee.kmp.apps.brick.di

import io.github.lee.brick.kmp.config.AppConfig
import io.github.lee.brick.kmp.network.auth.TokenProvider
import io.github.lee.brick.kmp.network.toKtor
import io.github.lee.brick.kmp.secrets.SecretStore
import io.github.lee.brick.kmp.session.SecretSession
import io.github.lee.brick.kmp.session.Session
import io.github.lee.kmp.apps.brick.auth.AUTH_RAW_CLIENT
import io.github.lee.kmp.apps.brick.auth.AuthRepository
import io.github.lee.kmp.apps.brick.PlatformDefaults
import io.github.lee.kmp.apps.brick.platformDefaults
import io.ktor.client.HttpClient
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * app 层的装配：只放**跨 feature、和宿主相关**的东西（配置、客户端、登录态、平台能力）。
 *
 * 为什么 feature 的 Repo / Api / VM 不写在这里：
 * 它们各自在模块内声明 `XxxModule`，app 只负责把 appModule 和它们一起 `modules(...)`。
 * 这样删一个 feature = 删目录 + 删 modules(...) 里的一行，app 不会留下半截引用。
 *
 * 三种作用域，选错了会出真 bug：
 * - `single { }`：进程内唯一。HttpClient 必须 single——每次新建就是一个新的连接池 + 线程池；
 * - `factory { }`：每次 `get()` 都新建，无状态、可带运行时参数的东西用它；
 * - `viewModelOf(::Xxx)`：跟着 ViewModelStoreOwner 走，页面里 `koinViewModel()` 取。
 */
val appModule = module {

    //== 平台能力 ============================================================
    // SecretStore 的实现要平台参数（Android 要 Context、桌面要目录、iOS 走 Keychain），
    // 只能在各自的源集里造，所以 common 侧只剩一个 expect 工厂
    single { platformDefaults() }

    // 一个 App 只有这一个配置：baseUrl 在这里归一化，环境的日志阈值也从这里推
    single { AppConfig(baseUrl = DEMO_BASE_URL, buildInfo = get<PlatformDefaults>().buildInfo) }

    single<SecretStore> { get<PlatformDefaults>().secretStore }

    //== 登录态 ==============================================================
    // SecretSession 同时是 Session（UI 看登录态）和 TokenProvider（网络层取 token），
    // 两者必须是同一个实例：否则"UI 认为已登录"和"请求带什么 token"会各说各话
    single {
        SecretSession(
            secrets = get(),
            // 刷新必须走**裸客户端**：带 BrickAuth 的客户端 401 会再触发刷新，绕成死循环
            refreshCall = { staleRefreshToken -> get<AuthRepository>().refreshToken(staleRefreshToken) },
            namespace = "brick.demo",
        )
    }
    single<Session> { get<SecretSession>() }
    single<TokenProvider> { get<SecretSession>() }

    //== HttpClient（两条：裸的给登录/刷新，带 token 的给业务）================

    // 假后端的状态容器：两个客户端共用同一个实例，"登录拿到的 token"才对业务客户端立刻生效。
    // 换真后端时这一行和 MockClient.kt / DemoBackend.kt 一起删
    single { DemoBackend() }

    single<HttpClient>(named(AUTH_RAW_CLIENT)) {
        createMockClient(backend = get(), logLevel = get<AppConfig>().logLevel.toKtor())
    }

    single<HttpClient> {
        createMockClient(
            backend = get(),
            logLevel = get<AppConfig>().logLevel.toKtor(),
            tokenProvider = get<SecretSession>(),
        )
    }
}

/**
 * demo 后端是 `MockEngine`，仓库里没有对应的真服务，五个平台不起 `:server` 也能跑通整条链路。
 *
 * 接真后端时：把这个地址换成真地址，`appModule` 里两个 `createMockClient(...)` 换成
 * `createHttpClient(tokenProvider = ...)`，`MockClient.kt` / `DemoBackend.kt` 删掉。
 */
internal const val DEMO_BASE_URL: String = "http://mock.brick.local"
