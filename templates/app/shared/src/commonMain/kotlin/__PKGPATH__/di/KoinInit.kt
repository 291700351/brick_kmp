package __APP_ID__.di

import __APP_ID__.feature.hello.helloModule
import io.github.lee.brick.kmp.boot.brickBootModules
import io.github.lee.brick.kmp.boot.brickStart
import io.github.lee.brick.kmp.config.BuildInfo
import org.koin.core.Koin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/**
 * 后端根地址，**整个 app 只写这一处**。
 *
 * 拼接口路径用 `AppConfig.url("v1", "notes")`，别在 Repository 里再拼一次 baseUrl——
 * 尾斜杠、双斜杠这些坑只在 `AppConfig` 里修一次。要按包型分环境，把 [BASE_URL] 换成
 * 按 `BuildInfo.isDebug` 分支（Android 的 debug 标记来自安装包的 DEBUGGABLE 位）。
 */
private const val BASE_URL: String = "https://api.example.com"

/**
 * app 级单例放这里：**跨 feature、和宿主相关**的东西。
 *
 * 平台构建信息、`AppConfig`、`HttpClient`、日志已由 `brick_boot` 装好，不用在这重复写：
 * 需要就直接 `koinInject<HttpClient>()` / `koinInject<AppConfig>()`。
 *
 * feature 的 Repo / VM 不写在这——它们各自在模块内声明 `XxxModule`，app 只负责把列表拼起来。
 * 删一个 feature = 删目录 + 删 [brickModules] 里的一行。
 */
val appModule: Module = module {
    // singleOf(::XxxRepository)
    // viewModelOf(::XxxViewModel)
}

/**
 * 全 app 的模块清单：**接一个 feature 就在这加一项**。
 * 宿主和 `@Preview` 都只认这一个列表，避免"Android 加了、桌面忘了加"这种分叉。
 */
val brickModules: List<Module> = listOf(appModule, helloModule)

/**
 * 启动依赖容器：一行。配置、网络、日志都进 `brickStart` 了，加 feature 不需要动这里。
 *
 * 由各宿主入口调用一次：
 * - Android：`Application.onCreate()`（进程级，Activity 重建不会重开容器）；
 * - 桌面 / Web：`main()` 里、第一次组合之前；
 * - iOS：`MainViewController()` 里。
 *
 * 幂等（Xcode 预览会重复调入口），所以宿主侧不用自己判重。
 */
fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin =
    brickStart(baseUrl = BASE_URL, modules = brickModules, declaration = declaration)

/**
 * `@Preview` 用的容器内容：和 [startBrickKoin] 一致，只是 `buildInfo` 显式给。
 *
 * 预览没有 `Application.onCreate`，容器里没有 `Context`，让 Android 版 `platformBuildInfo()`
 * 去查 `PackageManager` 会直接失败——所以预览必须绕开那次平台探测。
 */
fun previewModules(): List<Module> =
    brickBootModules(baseUrl = BASE_URL, buildInfo = BuildInfo("preview", 0L, isDebug = true)) + brickModules
