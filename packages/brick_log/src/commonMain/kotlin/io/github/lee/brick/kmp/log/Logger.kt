package io.github.lee.brick.kmp.log

/**
 * 日志级别，与 `android.util.Log` 对齐（VERBOSE < DEBUG < INFO < WARN < ERROR）。
 *
 * `NONE` 只用来表示"这个阈值以下不输出"，不参与比较大小之外的语义。
 */
enum class LogLevel {
    VERBOSE,
    DEBUG,
    INFO,
    WARN,
    ERROR,
    NONE,
}

/** 唯一需要实现的接口：平台实现只负责"把一行字送到该去的地方"。 */
interface Logger {

    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null)
}

fun Logger.v(tag: String, message: String) = log(LogLevel.VERBOSE, tag, message)

fun Logger.d(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)

fun Logger.i(tag: String, message: String) = log(LogLevel.INFO, tag, message)

fun Logger.w(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.WARN, tag, message, throwable)

fun Logger.e(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.ERROR, tag, message, throwable)

/**
 * 按阈值过滤，包在真实实现外面。
 *
 * 为什么用装饰器而不是在实现里判断：release 想"只留 WARN 以上"时，只换装饰器的参数，
 * 平台实现完全不用动；测试里也能直接量"低于阈值的调用没有往下传"。
 */
class ThresholdLogger(
    private val delegate: Logger,
    private val minLevel: LogLevel = LogLevel.DEBUG,
) : Logger {

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        if (level.ordinal < minLevel.ordinal) return
        delegate.log(level, tag, message, throwable)
    }
}

/**
 * 各平台的默认输出：Android 走 `Logcat`，iOS 走 `NSLog`，JVM 走 stdout，Web 走 `console`。
 */
expect fun platformLogger(): Logger
