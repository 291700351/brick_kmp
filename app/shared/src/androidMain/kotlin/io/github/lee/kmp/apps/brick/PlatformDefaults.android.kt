package io.github.lee.kmp.apps.brick

import android.content.Context
import android.content.pm.ApplicationInfo
import io.github.lee.brick.kmp.config.BuildInfo
import io.github.lee.brick.kmp.secrets.AndroidSecretStore
import org.koin.mp.KoinPlatformTools

/**
 * Android：`Context` 由 `BrickApplication` 的 `androidContext()` 注册进容器，这里直接取。
 *
 * 为什么不用 app/shared 自己的 `BuildConfig`：那是这个 library 模块的 BuildConfig，
 * 版本号取到的是库的版本。宿主的版本要用 `PackageManager` 查，`DEBUGGABLE` 标记也来自安装包本身。
 */
@Suppress("DEPRECATION") // versionCode 是 Int；longVersionCode 要 API 28，这里 minSdk 更低
actual fun platformDefaults(): PlatformDefaults {
    val context: Context = KoinPlatformTools.defaultContext().get().get()
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    return PlatformDefaults(
        secretStore = AndroidSecretStore(context = context, namespace = "brick-demo"),
        buildInfo = BuildInfo(
            versionName = packageInfo.versionName ?: "0.0.0",
            versionCode = packageInfo.versionCode.toLong(),
            isDebug = debuggable,
        ),
        // 系统会自己清理 cacheDir（空间不足时），正合"图片可再生"的语义
        cacheDir = context.cacheDir.absolutePath,
    )
}
