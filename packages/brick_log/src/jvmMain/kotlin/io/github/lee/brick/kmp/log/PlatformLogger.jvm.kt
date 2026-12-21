package io.github.lee.brick.kmp.log

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 桌面端打到 stdout：带时间戳，方便和服务端日志对齐看时序。
 *
 * 不引日志框架（logback / slf4j）：库不该替宿主选日志后端，需要接的话宿主 `install()` 一个
 * 自定义 [Logger] 就行。
 */
actual fun platformLogger(): Logger = object : Logger {
    private val formatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val time = LocalTime.now().format(formatter)
        println("$time ${level.name.first()}/$tag: $message")
        throwable?.printStackTrace()
    }
}
