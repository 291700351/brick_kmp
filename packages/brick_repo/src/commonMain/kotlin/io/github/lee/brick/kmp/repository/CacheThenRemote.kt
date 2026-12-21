package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.coroutines.cancellation.CancellationException

/**
 * 缓存优先 + 远端刷新（stale-while-revalidate），发射序列：
 *
 * ```
 * Loading → Success(缓存) → Success(远端新数据)
 *                       ↘ Success(缓存, warning = 远端错误)   // 远端失败且已有缓存
 * ```
 *
 * 核心语义：远端失败绝不抹掉已经展示的数据。有缓存时补发一次 Success(同数据, warning)，
 * UI 据此显示顶部提示条而不是整页错误态；只有缓存为空时才发 Failure。
 *
 * 副作用一律降级：读缓存抛异常 → 当作无缓存；写缓存抛异常 → 忽略，不影响本次结果。
 */
fun <T> cacheThenRemote(
    mapper: ExceptionMapper = DefaultExceptionMapper,
    fromCache: suspend () -> T?,
    fromRemote: suspend () -> ApiResponse<T>,
    writeCache: suspend (T) -> Unit = {},
    isEmpty: (T) -> Boolean = { false },
): Flow<ResultStatus<T>> = flow {
    emit(ResultStatus.Loading)

    val cached = runCatching { fromCache() }.getOrNull()
    val hasCache = cached != null && !isEmpty(cached)
    if (cached != null) {
        emit(if (hasCache) ResultStatus.Success(cached) else ResultStatus.Empty)
    }

    when (val remote = safeCall(mapper, isEmpty, fromRemote)) {
        is ResultStatus.Success -> {
            // 写缓存是尽力而为：缓存写坏了不该把这次拿到的远端结果也废掉（下次请求会重写）。
            // 不用 runCatching 是为了不留下一个没人看的 Result；取消要原样抛出。
            try {
                writeCache(remote.data)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // 忽略：缓存失败不影响本次结果
            }
            emit(remote)
        }

        is ResultStatus.Failure -> emit(
            if (hasCache) ResultStatus.Success(cached, warning = remote.error) else remote,
        )

        else -> emit(remote)
    }
}
