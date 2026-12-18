package io.github.lee.brick.kmp.foundation

import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

object ErrorCode {
    const val UNKNOWN: Int = -1
    const val SERIALIZATION: Int = -2
    const val NETWORK: Int = -3
    const val TIMEOUT: Int = -4
    const val EMPTY_BODY: Int = -5
}

fun interface ExceptionMapper {
    fun map(t: Throwable): AppException
}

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

internal expect fun mapPlatformException(t: Throwable): AppException?

fun Throwable.toAppException(mapper: ExceptionMapper = DefaultExceptionMapper): AppException =
    mapper.map(this)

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
