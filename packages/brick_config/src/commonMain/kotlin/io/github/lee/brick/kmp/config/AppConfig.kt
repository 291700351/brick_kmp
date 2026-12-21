package io.github.lee.brick.kmp.config

import io.github.lee.brick.kmp.log.LogLevel

/** 构建环境。 */
enum class Environment {
    DEBUG,
    STAGING,
    RELEASE,
}

/**
 * 构建产物的信息，由**各端的构建系统**填（Android 的 `BuildConfig`、iOS 的 `NSBundle`、
 * 桌面的 manifest）。
 *
 * 为什么不在这里 `expect` 一个实现：库模块的 `BuildConfig` 是自己那个模块的，不是宿主 App 的，
 * 用错了会静默给出错误的版本号——比拿不到更糟。让 App 显式传进来，错了编译期就发现。
 */
data class BuildInfo(
    val versionName: String,
    val versionCode: Long,
    val isDebug: Boolean,
)

/**
 * 运行时配置：一个 App 只该有这一个。
 *
 * 解决的是"`baseUrl` 散落在十几个地方、调试包和线上包各写一份"的问题：
 * 环境决定日志阈值和默认超时，`url()` 负责拼路径（尾斜杠、双斜杠这些坑只在这一处修）。
 *
 * ```kotlin
 * val config = AppConfig(
 *     baseUrl = if (BuildConfig.DEBUG) "https://dev.api.test" else "https://api.test",
 *     buildInfo = BuildInfo(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong(), BuildConfig.DEBUG),
 * )
 *
 * single { config }
 * single { createHttpClient(tokenProvider = get(), logLevel = config.logLevel) }
 * ```
 */
class AppConfig(
    baseUrl: String,
    val buildInfo: BuildInfo,
    val environment: Environment = if (buildInfo.isDebug) Environment.DEBUG else Environment.RELEASE,
) {

    /**
     * 归一化后的 baseUrl：**一定**不以 `/` 结尾。
     *
     * 归一化在构造时做一次，`url()` 就永远不用再判断"有没有重复斜杠"。
     */
    val baseUrl: String = baseUrl.trimEnd('/')

    init {
        require(this.baseUrl.isNotEmpty()) { "baseUrl 不能为空" }
        require(this.baseUrl.startsWith("http://") || this.baseUrl.startsWith("https://")) {
            "baseUrl 必须是绝对地址（http/https），当前是「${this.baseUrl}」"
        }
    }

    /** 按环境给日志阈值：调试全开，预发只要 INFO，线上只留 WARN 以上。 */
    val logLevel: LogLevel
        get() = when (environment) {
            Environment.DEBUG -> LogLevel.DEBUG
            Environment.STAGING -> LogLevel.INFO
            Environment.RELEASE -> LogLevel.WARN
        }

    /**
     * 拼接口路径，两头的斜杠都吃掉：
     * `url("v1/users")` / `url("/v1/users")` / `url("v1", "users")` 结果一致。
     */
    fun url(vararg segments: String): String {
        val path = segments
            .flatMap { it.split('/') }
            .filter { it.isNotEmpty() }
            .joinToString("/")
        return if (path.isEmpty()) baseUrl else "$baseUrl/$path"
    }

    /** 预发和调试包肉眼可区分，避免拿错包装线上问题。 */
    val isRelease: Boolean get() = environment == Environment.RELEASE

    override fun toString(): String =
        "AppConfig(environment=$environment, baseUrl=$baseUrl, version=${buildInfo.versionName})"
}
