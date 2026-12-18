package io.github.lee.brick.kmp.foundation

import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/**
 * SDK 内部错误码，只用负数，避免和后端业务码（正数）撞。
 *
 * | 常量 | 值 | 含义 |
 * |---|---|---|
 * | [UNKNOWN] | -1 | 兜底，无法归类 |
 * | [SERIALIZATION] | -2 | JSON 结构不符、网关返回 HTML |
 * | [NETWORK] | -3 | 连接失败、DNS、SSL、连接被断开 |
 * | [TIMEOUT] | -4 | 请求/连接/读取超时，默认重试策略只认这个和 NETWORK |
 * | [EMPTY_BODY] | -5 | HTTP 2xx 但响应体为空 |
 *
 * 传输层错误不在这张表里：它们是 `-HTTP 状态码`（`-401`、`-500`），区间 -599..-100。
 */
object ErrorCode {
    const val UNKNOWN: Int = -1
    const val SERIALIZATION: Int = -2
    const val NETWORK: Int = -3
    const val TIMEOUT: Int = -4
    const val EMPTY_BODY: Int = -5
}

/** 异常收敛策略。换一套映射规则（比如埋点上报前先脱敏）时实现它即可。 */
fun interface ExceptionMapper {
    fun map(t: Throwable): AppException
}

/**
 * 默认映射：把任何异常压成一个 [AppException]。
 *
 * 判定顺序是有讲究的，别随手调换：
 * 1. [AppException] 原样返回（上层已经收敛过，不要二次包装丢了 code）；
 * 2. [SerializationException] → [ErrorCode.SERIALIZATION]；
 * 3. [CancellationException] **重新抛出**——协程取消不是错误，吞掉会让 `viewModelScope` 的取消失效；
 * 4. 平台细分异常（`mapPlatformException`）；
 * 5. `kotlinx.io.IOException` → [ErrorCode.NETWORK]，这是唯一能在 common 里认出的跨平台网络异常；
 * 6. 兜底 [ErrorCode.UNKNOWN]。
 */
object DefaultExceptionMapper : ExceptionMapper {

    override fun map(t: Throwable): AppException = when (t) {
        is AppException -> t
        is SerializationException -> AppException(ErrorCode.SERIALIZATION, "数据解析失败", t)
        is CancellationException -> throw t
        else -> mapPlatformException(t) ?: mapIoException(t) ?: unknown(t)
    }

    private fun mapIoException(t: Throwable): AppException? =
        if (t is IOException) AppException(ErrorCode.NETWORK, "网络连接异常", t) else null

    private fun unknown(t: Throwable): AppException = AppException(
        code = ErrorCode.UNKNOWN,
        msg = t.message?.takeIf { it.isNotBlank() } ?: t::class.simpleName ?: "未知错误",
        cause = t,
    )
}

/**
 * 各平台细分异常识别，只有 4 份 actual：`androidMain` / `jvmMain` / `nativeMain` / `webMain`。
 *
 * 不要给 `appleMain`、`iosMain` 再写 actual——会与 `nativeMain` 的声明重复冲突。
 * Kotlin/Native 侧故意返回 null：Ktor 的 Darwin / Curl 引擎已经把 `NSURLError` 包成 `IOException`，
 * 上面的 `mapIoException` 已经接住了。
 */
internal expect fun mapPlatformException(t: Throwable): AppException?

/** 把任意异常转成 [AppException]。 */
fun Throwable.toAppException(mapper: ExceptionMapper = DefaultExceptionMapper): AppException =
    mapper.map(this)

/**
 * 同步代码的安全调用：成功 → [ResultStatus.Success]，失败 → [ResultStatus.Failure]。
 *
 * 协程取消会原样抛出，不会被吞成 Failure。
 */
inline fun <T> catching(
    mapper: ExceptionMapper = DefaultExceptionMapper,
    block: () -> T,
): ResultStatus<T> = try {
    ResultStatus.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ResultStatus.Failure(mapper.map(e))
}
