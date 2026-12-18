package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.Flow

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

    /** 缓存优先 + 远端刷新，复用本 Repository 配置的 mapper。语义见同名顶层函数。 */
    protected fun <T> cacheThenRemote(
        fromCache: suspend () -> T?,
        fromRemote: suspend () -> ApiResponse<T>,
        writeCache: suspend (T) -> Unit = {},
        isEmpty: (T) -> Boolean = { false },
    ): Flow<ResultStatus<T>> = io.github.lee.brick.kmp.repository.cacheThenRemote(
        mapper = mapper,
        fromCache = fromCache,
        fromRemote = fromRemote,
        writeCache = writeCache,
        isEmpty = isEmpty,
    )

    private suspend fun <T> dispatch(block: suspend () -> ResultStatus<T>): ResultStatus<T> {
        val policy = retryPolicy
        return if (policy == null) block() else retrying(policy, block)
    }
}
