package io.github.lee.kmp.apps.baby.di

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.LogLevel
import io.github.lee.brick.kmp.log.platformLogger
import io.github.lee.brick.kmp.secrets.SecretStore
import io.github.lee.kmp.apps.baby.feature.track.trackModule
import io.github.lee.kmp.apps.baby.platform.platformSecretStore
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools

/**
 * app 级单例：**跨 feature、和宿主相关**的东西。
 *
 * v1 只有 SecretStore（库口令、设备标识）。`HttpClient` / `AppConfig` 等接后端时再加。
 */
val appModule: Module = module {
    single<SecretStore> { platformSecretStore() }
}

/** 全 app 的模块清单：接一个 feature 就在这加一项。 */
val brickModules: List<Module> = listOf(appModule, trackModule)

/**
 * 启动依赖容器，由各宿主入口调用一次（Android 在 `Application.onCreate`，其余在 `main`）。
 *
 * 幂等：已经启动过就返回已有容器（Compose 预览会重复调入口，重复 startKoin 会抛异常）。
 */
fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin {
    KoinPlatformTools.defaultContext().getOrNull()?.let { return it }

    val koin = startKoin {
        modules(brickModules)
        declaration()
    }.koin

    // 日志只在这一处安装：分散到三个宿主，迟早有一个漏了
    BrickLog.install(platformLogger(), minLevel = LogLevel.DEBUG)

    return koin
}
