package io.github.lee.kmp.apps.brick.feature

import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.mapData
import io.github.lee.brick.kmp.network.KtorExceptionMapper
import io.github.lee.brick.kmp.repository.Page
import io.github.lee.brick.kmp.repository.Repository
import io.github.lee.brick.kmp.repository.RetryPolicy

/**
 * 数据出口：网络层信封 → [ResultStatus] + [Page]。
 *
 * `Repository` 已经包好了三件事，子类只写取数：
 * 异常映射（[KtorExceptionMapper] 把超时收敛到 `ErrorCode.TIMEOUT`）、
 * 重试（[RetryPolicy]，只重网络与超时，业务失败不重试）、业务失败 → `Failure`。
 */
class DemoRepository(
    private val api: DemoApi,
) : Repository(KtorExceptionMapper, RetryPolicy(maxAttempts = 3)) {

    suspend fun page(cursor: String?): ResultStatus<Page<DemoItem>> =
        request(isEmpty = { it.items.isEmpty() }) { api.page(cursor) }
            .mapData { Page(items = it.items, nextCursor = it.nextCursor) }
}
