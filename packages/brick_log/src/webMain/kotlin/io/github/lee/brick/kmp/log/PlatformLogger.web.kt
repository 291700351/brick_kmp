package io.github.lee.brick.kmp.log

/**
 * Web 走 `console`：按级别选 debug / info / warn / error，浏览器 DevTools 里能按级别过滤。
 *
 * js 与 wasmJs 两个目标共用这份 actual（同一个 `-js` 产物），所以这里只碰标准 console API。
 */
actual fun platformLogger(): Logger = object : Logger {

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val line = "$tag: $message"
        when (level) {
            LogLevel.VERBOSE, LogLevel.DEBUG -> console.debug(line, throwable)
            LogLevel.INFO -> console.info(line)
            LogLevel.WARN -> console.warn(line, throwable)
            LogLevel.ERROR -> console.error(line, throwable)
            LogLevel.NONE -> Unit
        }
    }
}
