package io.github.lee.kmp.apps.brick.di

import io.github.lee.brick.kmp.config.AppConfig
import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.platformLogger
import io.github.lee.kmp.apps.brick.auth.authModule
import io.github.lee.kmp.apps.brick.demo.demoModule
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.mp.KoinPlatformTools

/**
 * 全 app 的模块清单：**接一个 feature 就在这加一项**。
 *
 * 宿主和 `@Preview` 都只认这一个列表，避免"Android 加了 demo、桌面忘了加"这种分叉。
 */
val brickModules: List<Module> = listOf(appModule, authModule, demoModule)

/**
 * 启动依赖容器。**由各宿主入口调用一次**，而不是在 `App()` 里：
 *
 * - Android：`Application.onCreate()`（进程级，Activity 重建不会重开容器，
 *   这也是为什么 single 的 HttpClient 能跨屏幕复用连接池）；同时在这里 `androidContext()`，
 *   让将来的 DataStore / SQLCipher 能直接 `get<Context>()`；
 * - 桌面 / Web：`main()` 里、第一次组合之前；
 * - iOS：`MainViewController()` 里（Xcode canvas 会重复调入口，所以这里做幂等）。
 *
 * 幂等：已经启动过就返回已有容器，不重复 `startKoin`（重复会让 Koin 抛异常）。
 *
 * 为什么不用 `GlobalContext.getOrNull()`：那是平台源集里的对象（jvm/native/js 各一份），
 * koin-core 的 **commonMain 里没有它**，common 代码引用会 "Unresolved reference"。
 * 跨平台唯一入口是 `KoinPlatformTools.defaultContext()`，返回 commonMain 的 `KoinContext` 接口。
 */
fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin {
    KoinPlatformTools.defaultContext().getOrNull()?.let { return it }

    val koin = startKoin {
        modules(brickModules)
        declaration()
    }.koin

    // 日志阈值由环境决定（debug=DEBUG / staging=INFO / release=WARN），而环境在 AppConfig 里，
    // AppConfig 又在容器里——所以只能等容器起来再装。只在这一处 install：
    // 分散到各宿主安装，四个平台迟早有一个漏了，线上就会把 token 打进日志
    BrickLog.install(platformLogger(), koin.get<AppConfig>().logLevel)

    return koin
}
