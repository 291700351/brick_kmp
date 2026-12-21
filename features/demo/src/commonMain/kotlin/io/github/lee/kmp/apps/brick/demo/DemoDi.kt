package io.github.lee.kmp.apps.brick.demo

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * 本 feature 的依赖图：**feature 自己的对象自己声明**，向 app 只索取"我需要的抽象"。
 *
 * app 那边看到的只有 `demoModule` 这一个 val，看不到 [DemoApi] / [DemoRepository] / 构造顺序。
 * 删掉这个 feature 时，`modules(appModule, demoModule)` 里删一项就干净了。
 *
 * 依赖链：`DemoViewModel <- DemoRepository <- DemoApi <- HttpClient(由 appModule 提供)`
 * —— 这四层全是 `get()` 自动接的，没有一处手写 `new`。
 */
val demoModule = module {

    // 接真后端时这一行换成 app 提供的配置（例如 `DemoConfig(baseUrl)` 由 appModule 声明 single），
    // 现在 mock 引擎不校验域名，先固定一个演示地址
    single { DemoApi(get(), baseUrl = MOCK_BASE_URL) }

    // Repo 无状态，single 即可；如果它持有页面级状态（比如搜索词缓存），改成 factory
    single { DemoRepository(get()) }

    // 和 ViewModelStoreOwner 同生命周期，页面里 `koinViewModel()` 取。
    // 用 viewModelOf(::DemoViewModel) 而不是 viewModel { DemoViewModel(get()) }：
    // 构造函数加了参数时这里不用改
    viewModelOf(::DemoViewModel)
}

private const val MOCK_BASE_URL: String = "http://mock.brick.local"
