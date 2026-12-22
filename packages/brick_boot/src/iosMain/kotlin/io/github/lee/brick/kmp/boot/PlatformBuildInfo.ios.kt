package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.BuildInfo
import platform.Foundation.NSBundle
import platform.Foundation.NSTemporaryDirectory

/**
 * iOS：版本号读宿主 `Info.plist` 的 `CFBundleShortVersionString` / `CFBundleVersion`。
 *
 * `isDebug` 这里恒为 `true`：Xcode 的 Debug/Release 是**编译配置**，Kotlin 侧唯一能问的
 * `Platform.isDebugBinary` 是 opt-in 实验 API，库不该为了一个布尔值去锁一个实验性符号。
 * 正式 App 要区分包型，就在 xcconfig 里把标志注进 `Info.plist`，再由宿主显式传
 * `brickStart(..., buildInfo = ...)` —— 那本来就是构建脚本该干的事。
 */
actual fun platformBuildInfo(): BuildInfo {
    val bundle = NSBundle.mainBundle
    val versionName = bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
    val versionCode = (bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String)?.toLongOrNull()

    return BuildInfo(
        versionName = versionName ?: "0.1.0",
        versionCode = versionCode ?: 1L,
        isDebug = true,
    )
}
