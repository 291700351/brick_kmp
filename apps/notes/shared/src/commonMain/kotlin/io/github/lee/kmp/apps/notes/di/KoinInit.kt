package io.github.lee.kmp.apps.notes.di

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.platformLogger
import io.github.lee.kmp.apps.notes.feature.hello.helloModule
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools

/** app 级单例放这里（HttpClient、Repository、配置……）。 */
val appModule: Module = module {
    // singleOf(::AppConfig)
    // single { createHttpClient() }
}

/**
 * 全 app 的模块清单：**接一个 feature 就在这加一项**。
 * 宿主和 `@Preview` 都只认这一个列表，避免"Android 加了、桌面忘了加"这种分叉。
 */
val brickModules: List<Module> = listOf(appModule, helloModule)

/**
 * 启动依赖容器，**由各宿主入口调用一次**：
 * - Android：`Application.onCreate()`（进程级，Activity 重建不会重开容器）；
 * - 桌面 / Web：`main()` 里、第一次组合之前；
 * - iOS：`MainViewController()` 里。
 *
 * 幂等：已经启动过就返回已有容器（Xcode 预览会重复调入口，重复 startKoin 会抛异常）。
 *
 * 为什么不用 `GlobalContext.getOrNull()`：那是平台源集里的对象，koin-core 的 commonMain
 * 没有它，common 代码引用会 "Unresolved reference"。跨平台唯一入口是 `KoinPlatformTools`。
 */
fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin {
    KoinPlatformTools.defaultContext().getOrNull()?.let { return it }

    val koin = startKoin {
        modules(brickModules)
        declaration()
    }.koin

    // 只在这一处安装日志：分散到各宿主，四个平台迟早有一个漏了，线上就把敏感值打进日志
    BrickLog.install(platformLogger())

    return koin
}
