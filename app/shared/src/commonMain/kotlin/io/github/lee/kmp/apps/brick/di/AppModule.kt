package io.github.lee.kmp.apps.brick.di

import io.github.lee.brick.kmp.network.createHttpClient
import io.ktor.client.HttpClient
import org.koin.dsl.module

/**
 * app 层的装配：只放**跨 feature、和宿主相关**的东西（HttpClient、环境配置、平台能力）。
 *
 * 为什么 feature 的 Repo / Api / VM 不写在这里：
 * 它们各自在模块内声明 `XxxModule`，app 只负责把 appModule 和它们一起 `modules(...)`。
 * 这样删一个 feature = 删目录 + 删 modules(...) 里的一行，app 不会留下半截引用；
 * 而如果全写在这个文件里，feature 一多这里就是个 300 行的上帝对象。
 *
 * 三种作用域，选错了会出真 bug：
 * - `single { }`：进程内唯一。HttpClient 必须 single——每次新建就是一个新的连接池 + 线程池；
 * - `factory { }`：每次 `get()` 都新建，无状态、可带运行时参数的东西用它；
 * - `viewModelOf(::Xxx)`：跟着 ViewModelStoreOwner 走，页面里 `koinViewModel()` 取。
 */
val appModule = module {
    // 真客户端（OkHttp / Darwin / Js 由 brick_network 的 platformHttpEngine 分派）和
    // MockEngine 两条路都在这里：切换只动 DEMO_USE_MOCK 一个常量，feature 一行都不用改。
    single<HttpClient> { if (DEMO_USE_MOCK) createMockClient() else createHttpClient() }
}

/**
 * demo 的 baseUrl 是 `http://mock.brick.local`，仓库里没有对应的真后端，所以默认走 mock，
 * 五个平台都不起 `:server` 也能跑通整条链路。
 *
 * 接真后端时：把这里改成 `false`、`features/demo/.../DemoDi.kt` 里的 `MOCK_BASE_URL` 换成真地址，
 * `MockClient.kt` 整个删掉。注意顺序——先换 baseUrl 再关 mock，否则第一屏就是 DNS 失败。
 */
private const val DEMO_USE_MOCK: Boolean = true
