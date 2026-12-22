package io.github.lee.brick.kmp.log

/**
 * Web（js 与 wasmJs 共用一份）：按级别选 debug / info / warn / error，DevTools 里能按级别过滤。
 *
 * 为什么这里不直接写 `console`：`console` 是宿主全局，Kotlin 只在 **js** 目标的 stdlib 里声明了它，
 * wasmJs 没有。两个目标共用一个 `webMain` 时，metadata 编译按"每个目标都得能解析"来校验，
 * 于是 `compileWebMainKotlinMetadata` 直接报 `Unresolved reference 'console'`。
 * 换 `kotlinx-browser` 也不行：0.6.1 的 `kotlinx.browser` 只剩 window / document /
 * localStorage / sessionStorage，`console` 在 0.1.x 之后被移除了。
 * 所以把"往 console 写一行"下沉成四个一行函数，选级别的逻辑留在这里，两个目标各写四行桥
 * （见 WebConsole.js.kt / WebConsole.wasmJs.kt），日志模块本身仍然零依赖。
 */
actual fun platformLogger(): Logger = object : Logger {

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        // 异常折进字符串，而不是当第二个参数传：wasmJs 不允许把 Kotlin 对象直接递给 JS，
        // 想让两个目标共用同一个签名，就只能先 toString。
        val line = buildString {
            append(tag).append(": ").append(message)
            throwable?.let { append('\n').append(it.stackTraceToString()) }
        }
        when (level) {
            LogLevel.VERBOSE, LogLevel.DEBUG -> consoleDebug(line)
            LogLevel.INFO -> consoleInfo(line)
            LogLevel.WARN -> consoleWarn(line)
            LogLevel.ERROR -> consoleError(line)
            LogLevel.NONE -> Unit
        }
    }
}

// 只给 web 目标用的四个桥函数：叶子源集各实现一份，逻辑一行都不重复。
internal expect fun consoleDebug(line: String)

internal expect fun consoleInfo(line: String)

internal expect fun consoleWarn(line: String)

internal expect fun consoleError(line: String)
