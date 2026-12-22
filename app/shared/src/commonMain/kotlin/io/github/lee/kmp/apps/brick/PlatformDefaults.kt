package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.config.BuildInfo
import io.github.lee.brick.kmp.secrets.SecretStore

/**
 * 一个 App 启动时各平台**唯一必须由宿主提供**的几样东西：敏感值存储、构建信息、缓存目录。
 *
 * 为什么打包成一个类而不是两个 expect 函数：它们的构造参数都是平台专属的
 * （Android 要 `Context`、桌面要目录、iOS 走 Keychain、Web 没有安全存储），
 * 分开写会出现 Android 侧为了拿 Context 去容器里翻两次。合成一个工厂，取一次就够。
 *
 * 为什么 `BuildInfo` 要从平台读，而不是在 common 里写死版本号：
 * 库里的 `BuildConfig` 是库自己那个模块的，不是宿主 App 的——用错了会静默给出错误版本，
 * 比拿不到更糟。宿主读自己的包信息，传进来。
 */
class PlatformDefaults(
    val secretStore: SecretStore,
    val buildInfo: BuildInfo,
    /**
     * 图片磁盘缓存的目录（绝对路径）；`null` = 这个平台没有可写文件系统（web）。
     *
     * 为什么挤进这个类，而不是让 `App()` 自己拼：只有平台源集知道自己的缓存目录在哪
     * （Android 是 `context.cacheDir`、iOS 是 `NSTemporaryDirectory()`、桌面来自 `brick_file`），
     * 而 `brick_file` 的 `AppDirs` **没有跨平台统一工厂**（jvm / android / ios 各一个），
     * common 侧拼不出来。平台参数已经集中在 `platformDefaults()` 这一个入口，多一项不多。
     */
    val cacheDir: String?,
)

/**
 * 各平台自己造：[PlatformDefaults.android.kt] / [PlatformDefaults.ios.kt] /
 * [PlatformDefaults.jvm.kt] / [PlatformDefaults.js.kt] / [PlatformDefaults.wasmJs.kt]。
 *
 * 只能在 Koin 启动之后调用（Android 的实现要从容器里取 `Context`，由
 * `BrickApplication` 的 `androidContext()` 注册）。
 */
expect fun platformDefaults(): PlatformDefaults
