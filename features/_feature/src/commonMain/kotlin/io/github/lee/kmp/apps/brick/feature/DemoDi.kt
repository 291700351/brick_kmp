package io.github.lee.kmp.apps.brick.feature

import io.github.lee.brick.kmp.config.AppConfig
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * 本 feature 的依赖图：自己的对象自己声明，app 只看见这一个 val。
 *
 * 复制模板后把它改名成 `OrderModule.kt` / `val orderModule`，
 * 然后在 `app/shared` 的 `KoinApplication { modules(appModule, demoModule) }` 里加一项。
 *
 * 依赖链：`DemoViewModel <- DemoRepository <- DemoApi <- HttpClient(app 提供)`
 * 全部由 `get()` 自动接，没有一处手写 `new`。
 */
val demoModule = module {

    // baseUrl 由 app 决定：appModule 里 `single { AppConfig(baseUrl = ...) }` 是唯一来源
    single { DemoApi(get(), baseUrl = get<AppConfig>().baseUrl) }

    // 无状态的 Repo 用 single；持有页面级状态（搜索词缓存之类）就换 factory
    single { DemoRepository(get()) }

    // 跟 ViewModelStoreOwner 同生命周期；用 viewModelOf(::Xxx) 而不是手写 lambda，
    // 构造函数加参数时这里不用动
    viewModelOf(::DemoViewModel)
}
