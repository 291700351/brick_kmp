package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlin.coroutines.cancellation.CancellationException

/**
 * 安全调用一个返回信封的接口：成功 → [ResultStatus.Success] / [ResultStatus.Empty]，
 * 任何异常 → [ResultStatus.Failure]（用 [mapper] 收敛成 `AppException`）。
 *
 * 协程取消会原样抛出，不会被吞成 Failure——否则 `viewModelScope` 的取消/页面销毁会失效。
 *
 * @param isEmpty 判定"成功但无数据"的谓词。
 */
suspend fun <T> safeCall(
    mapper: ExceptionMapper = DefaultExceptionMapper,
    isEmpty: (T) -> Boolean = { false },
    call: suspend () -> ApiResponse<T>,
): ResultStatus<T> = try {
    val value = call().requireData()
    if (isEmpty(value)) ResultStatus.Empty else ResultStatus.Success(value)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ResultStatus.Failure(mapper.map(e))
}

/** 直接返回裸值的安全调用，用于非信封接口（第三方 SDK、本地库等）。 */
suspend fun <T> safeCallValue(
    mapper: ExceptionMapper = DefaultExceptionMapper,
    call: suspend () -> T,
): ResultStatus<T> = try {
    ResultStatus.Success(call())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ResultStatus.Failure(mapper.map(e))
}

/** 无返回值的写操作，成功时是 `Success(Unit)`。 */
suspend fun safeCallUnit(
    mapper: ExceptionMapper = DefaultExceptionMapper,
    call: suspend () -> Unit,
): ResultStatus<Unit> = safeCallValue(mapper, call)
