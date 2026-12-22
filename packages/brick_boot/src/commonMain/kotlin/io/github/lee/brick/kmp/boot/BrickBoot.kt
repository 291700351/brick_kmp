package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.AppConfig
import io.github.lee.brick.kmp.config.BuildInfo
import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.platformLogger
import io.github.lee.brick.kmp.network.createHttpClient
import io.github.lee.brick.kmp.network.toKtor
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools

/**
 * 启动装配的全部内容：一个 `AppConfig`、一个 `HttpClient`、一次日志安装。
 *
 * 为什么打成 `List<Module>` 而不是让 app 自己在 `appModule` 里写三个 `single`：
 * 这三样是**每个 app 完全一样**的样板，复制到第 N 个 app 之后就不会有人再去改它了
 * （典型症状：加了 tokenProvider，线上那个 app 忘了加）。库里写一次，改一次全生效。
 *
 * @param baseUrl 后端根地址。`AppConfig` 会在构造时去尾斜杠并校验 http/https，
 *   拼路径用 `config.url("v1", "notes")`，不要在业务里自己加 `/`。
 * @param buildInfo 覆盖平台探测到的构建信息。`null` = 用 [platformBuildInfo]（正常启动都传 null）；
 *   只有 `@Preview` 这类"没有宿主进程"的场景才需要显式传，因为 Android 的实现要从容器里取 `Context`。
 */
fun brickBootModules(
    baseUrl: String,
    buildInfo: BuildInfo? = null,
): List<Module> = listOf(
    module {
        single { buildInfo ?: platformBuildInfo() }

        // 一个 App 只有这一个配置：baseUrl 归一化、日志阈值（DEBUG/WARN）都从这里出
        single { AppConfig(baseUrl = baseUrl, buildInfo = get<BuildInfo>()) }

        // 必须 single：每次 get 都 new 一遍 = 新连接池 + 新线程池，还会掐断进行中的请求。
        // 超时（15s/10s）、重试（2 次）、JSON、日志都由 createHttpClient 的默认值兜住
        single { createHttpClient(logLevel = get<AppConfig>().logLevel.toKtor()) }
    },
)

/**
 * 启动依赖容器，**app 侧只需要这一行**：
 *
 * ```kotlin
 * fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin =
 *     brickStart(baseUrl = BASE_URL, modules = brickModules, declaration = declaration)
 * ```
 *
 * 调用点仍是各宿主入口（Android 的 `Application.onCreate`、其余平台的 `main` / `MainViewController`），
 * 因为容器必须比 UI 活得久：放进 `setContent` 会随 Activity 重建反复 start/close，
 * 单例的 HttpClient 连接池跟着一起重开。
 *
 * 幂等：已经启动过就直接返回已有容器——Xcode 预览、Compose 预览会重复调入口，
 * 重复 `startKoin` 会抛 `KoinAppAlreadyStartedException`。
 */
fun brickStart(
    baseUrl: String,
    modules: List<Module> = emptyList(),
    buildInfo: BuildInfo? = null,
    declaration: KoinAppDeclaration = {},
): Koin {
    KoinPlatformTools.defaultContext().getOrNull()?.let { return it }

    val koin = startKoin {
        // 库的装配在前、app 的在后：同名类型以 app 的为准（Koin 是后定义覆盖先定义），
        // 这样 app 想换掉 HttpClient 或 AppConfig 时不改库、在自己的 module 里重定义一次就行
        modules(brickBootModules(baseUrl, buildInfo) + modules)
        declaration()
    }.koin

    // 日志只在这一处安装，阈值来自 AppConfig（DEBUG→DEBUG / STAGING→INFO / RELEASE→WARN）。
    // 分散到四个宿主的话，迟早有一个漏了，线上就把敏感值打进日志。
    // 此时容器已起、`androidContext()` 已注册，所以能安全解析 AppConfig。
    BrickLog.install(platformLogger(), minLevel = koin.get<AppConfig>().logLevel)

    return koin
}
