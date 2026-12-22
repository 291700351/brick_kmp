package io.github.lee.brick.kmp.boot

import android.content.Context
import android.content.pm.ApplicationInfo
import io.github.lee.brick.kmp.config.BuildInfo
import org.koin.mp.KoinPlatformTools

/**
 * Android：版本号与 `DEBUGGABLE` 标记都从**安装包本身**读。
 *
 * `Context` 由宿主在 `startKoin { androidContext(this) }` 里注册，所以这个函数只能在容器起来之后调
 * （[brickStart] 里解析 `AppConfig` 时已经是这个时机）。
 *
 * `@Preview` 没有 `Application.onCreate`，容器里没有 `Context`：预览想解析到配置/HttpClient，
 * 就给 `brickBootModules(...)` 显式传一个 `BuildInfo`，别让这个函数在预览里跑。
 */
@Suppress("DEPRECATION") // versionCode 是 Int；longVersionCode 要 API 28，库的 minSdk 比它低
actual fun platformBuildInfo(): BuildInfo {
    val context: Context = KoinPlatformTools.defaultContext().get().get()
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    return BuildInfo(
        versionName = packageInfo.versionName ?: "0.0.0",
        versionCode = packageInfo.versionCode.toLong(),
        isDebug = debuggable,
    )
}
