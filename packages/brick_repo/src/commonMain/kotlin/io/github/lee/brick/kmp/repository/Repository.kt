package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus

abstract class Repository(
    protected val mapper: ExceptionMapper = DefaultExceptionMapper,
    protected val retryPolicy: RetryPolicy? = null,
) {

    protected suspend fun <T> request(
        isEmpty: (T) -> Boolean = { false },
        call: suspend () -> ApiResponse<T>,
    ): ResultStatus<T> = dispatch { safeCall(mapper, isEmpty, call) }

    protected suspend fun <T> requestValue(
        call: suspend () -> T,
    ): ResultStatus<T> = dispatch { safeCallValue(mapper, call) }

    protected suspend fun <T> requestStatus(
        block: suspend () -> ResultStatus<T>,
    ): ResultStatus<T> = dispatch(block)

    private suspend fun <T> dispatch(block: suspend () -> ResultStatus<T>): ResultStatus<T> {
        val policy = retryPolicy
        return if (policy == null) block() else retrying(policy, block)
    }
}
