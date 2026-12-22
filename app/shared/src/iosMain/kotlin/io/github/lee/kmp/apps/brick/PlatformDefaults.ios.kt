package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.config.BuildInfo
import io.github.lee.brick.kmp.secrets.KeychainSecretStore
import platform.Foundation.NSBundle
import platform.Foundation.NSTemporaryDirectory

/**
 * iOS：token 走 Keychain，版本号读 `Info.plist`。
 *
 * `isDebug` 在 iOS 上没有 Android 那种安装包标记可查：Kotlin 侧能拿的是
 * `Platform.isDebugBinary`（要 opt-in 的实验 API）。这里**故意不查**，
 * 直接恒为 debug —— 这个 shared 模块目前只用于 demo；正式 App 应该用 xcconfig
 * 把 `DEBUG` 编译标志注进来，再由宿主显式传 `BuildInfo`。
 */
actual fun platformDefaults(): PlatformDefaults {
    val bundle = NSBundle.mainBundle
    val versionName = bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
    val versionCode = (bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String)?.toLongOrNull()

    return PlatformDefaults(
        secretStore = KeychainSecretStore(namespace = "brick-demo"),
        buildInfo = BuildInfo(
            versionName = versionName ?: "0.1.0",
            versionCode = versionCode ?: 1L,
            isDebug = true,
        ),
        // iOS 的临时目录同样由系统回收；App 自己的 Caches 目录要 Bookmark 才能拿，
        // demo 不需要那种持久性
        cacheDir = NSTemporaryDirectory(),
    )
}
