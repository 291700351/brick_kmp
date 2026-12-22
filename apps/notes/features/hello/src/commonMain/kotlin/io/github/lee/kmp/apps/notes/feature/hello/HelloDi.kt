package io.github.lee.kmp.apps.notes.feature.hello

import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * 这个 feature 的依赖清单，由 `shared/di/KoinInit.kt` 的 `brickModules` 汇总。
 *
 * 现在只有页面没有状态，所以是空的。要加 Repository / ViewModel 就写在这：
 *
 * ```kotlin
 * val helloModule: Module = module {
 *     singleOf(::HelloRepository)
 *     viewModelOf(::HelloViewModel)   // viewModelOf 来自 koin-core-viewmodel（:core 已 api 出去）
 * }
 * ```
 */
val helloModule: Module = module {
}
