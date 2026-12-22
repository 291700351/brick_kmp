package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.BuildInfo

/**
 * 平台探测的构建信息：版本名、版本号、是不是 Debug 包。
 *
 * 为什么这件事必须收在库里、由各平台实现，而不是让 app 传：
 * 它只能从**安装包自己**读（Android 的 `PackageManager`、iOS 的 `Info.plist`），
 * 而库模块的 `BuildConfig` 是库自己的版本号——用错了会静默给出错误版本，比拿不到更糟。
 * 让库按平台实现一次，app 就不必为了版本号写 4 个 actual（那是新 app 最容易抄错的地方）。
 *
 * 各平台实现：[platformBuildInfo] 的 android/jvm/ios/web 四个 actual。
 */
expect fun platformBuildInfo(): BuildInfo
