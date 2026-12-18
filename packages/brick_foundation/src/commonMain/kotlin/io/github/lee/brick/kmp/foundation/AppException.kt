package io.github.lee.brick.kmp.foundation

/**
 * 全库唯一的异常类型：网络失败、解析失败、业务失败、超时，最终都变成它。
 *
 * 这样 UI 层永远只有一个 `catch`/一个错误分支要处理，不用认识
 * `IOException`、`SerializationException`、`HttpRequestTimeoutException` 这些平台/框架类型。
 *
 * @param code 见 [ErrorCode]。正数 = 后端业务码；负数 = 传输层（`-HTTP 状态码`，如 -401）；-1..-5 = SDK 内部码。
 * @param msg 给用户看的提示语。用 `msg` 而不是 `message`，与信封字段名保持一致；
 *   构造时会传给 `Exception(message)`，所以 `e.message` 也能取到同一个值。
 * @param cause 原始异常，排查问题时用来取堆栈。
 */
class AppException(
    val code: Int,
    val msg: String,
    cause: Throwable? = null,
) : Exception(msg, cause) {

    override fun toString(): String = "AppException(code=$code, message=$msg)"
}
