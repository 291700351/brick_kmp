package io.github.lee.brick.kmp.log

import platform.Foundation.NSLog

/**
 * iOS 打到系统日志（Console.app / `idevicesyslog` 都看得到）。
 *
 * 用 `NSLog` 而不是 `println`：println 在 release 的 Xcode 控制台里不一定有输出，
 * 而 NSLog 进统一日志系统，用户设备上的崩溃现场才能回溯。
 */
actual fun platformLogger(): Logger = object : Logger {

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val suffix = throwable?.let { " | ${it::class.simpleName}: ${it.message}" } ?: ""
        NSLog("%@ %@/%@: %@%@", level.name, tag, message, suffix)
    }
}
