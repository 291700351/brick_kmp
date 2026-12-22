package io.github.lee.kmp.apps.baby.feature.track

import io.github.lee.kmp.apps.baby.feature.track.data.BabyDatabase
import io.github.lee.kmp.apps.baby.feature.track.data.TrackRepository
import io.github.lee.kmp.apps.baby.feature.track.data.databaseDirectory
import io.github.lee.kmp.apps.baby.feature.track.ui.TimelineViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * 这个 feature 的依赖清单，由 `shared/di/KoinInit.kt` 的 `brickModules` 汇总。
 *
 * `SecretStore` 由 app 层提供（各平台实现不同），这里只声明"我要一个 SecretStore"。
 */
val trackModule: Module = module {
    // 一个库文件全进程只能有一个实例（内部带连接池），所以是 single
    single { BabyDatabase(secrets = get(), directory = databaseDirectory()) }
    single { TrackRepository(database = get(), secrets = get()) }
    viewModelOf(::TimelineViewModel)
}
