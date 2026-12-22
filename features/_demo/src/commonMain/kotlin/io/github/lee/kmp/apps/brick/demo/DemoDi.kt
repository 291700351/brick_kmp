package io.github.lee.kmp.apps.brick.demo

import io.github.lee.brick.kmp.config.AppConfig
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

    // 地址只从 :AppConfig 取：它由 appModule 用 `DEMO_BASE_URL` 建出来，
    // 切真后端时改那一处，这里自动跟着走（feature 自己再写一份常量一定会漂移）
    single { DemoApi(get(), baseUrl = get<AppConfig>().baseUrl) }

    // Repo 无状态，single 即可；如果它持有页面级状态（比如搜索词缓存），改成 factory
    single { DemoRepository(get()) }

    // 和 ViewModelStoreOwner 同生命周期，页面里 `koinViewModel()` 取。
    // 用 viewModelOf(::DemoViewModel) 而不是 viewModel { DemoViewModel(get()) }：
    // 构造函数加了参数时这里不用改
    viewModelOf(::DemoViewModel)
}
