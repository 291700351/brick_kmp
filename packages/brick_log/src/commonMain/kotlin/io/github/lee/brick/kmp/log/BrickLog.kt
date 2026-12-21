package io.github.lee.brick.kmp.log

/**
 * 全局日志入口。
 *
 * 为什么给全局单例，而不是逼每个类都注入一个 `Logger`：日志出现在每一层（repo、network、db、vm），
 * 构造函数注入会让每个工厂都多一个"只为打日志"的参数。真正需要替身（测试断言日志内容）时，
 * 走 [install] 换实现即可，所以这里只保留"可替换"这一点，不做多实例。
 *
 * [addSecret] 是给 token / 口令用的：登记一次，之后所有日志里这个值都变成 `***`。
 */
object BrickLog : Logger {

    /** 输出端 + 阈值打包成一个不可变对象，替换时整体换掉，读路径永远拿到完整的一版。 */
    private class Sink(val logger: Logger, val minLevel: LogLevel)

    private var sink = Sink(platformLogger(), LogLevel.DEBUG)

    private val redactor = Redactor()

    /**
     * 换掉输出端。
     *
     * debug 包：`install(platformLogger(), LogLevel.DEBUG)`
     * release 包：`install(platformLogger(), LogLevel.WARN)`
     */
    fun install(logger: Logger, minLevel: LogLevel = LogLevel.DEBUG) {
        sink = Sink(logger, minLevel)
    }

    /** 登记一个整串都要打码的值（token、口令、签名）。 */
    fun addSecret(value: String?) = redactor.addSecret(value)

    fun clearSecrets() = redactor.clearSecrets()

    /** 供测试或特殊场景直接取脱敏器。 */
    fun redactor(): Redactor = redactor

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val current = sink
        if (level.ordinal < current.minLevel.ordinal) return
        current.logger.log(
            level = level,
            tag = tag,
            message = redactor.redact(message),
            throwable = throwable?.let {
                RedactedThrowable(redactor.redact(it.message ?: it.toString()), it)
            },
        )
    }
}
