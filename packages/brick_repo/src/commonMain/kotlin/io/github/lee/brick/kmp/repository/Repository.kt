package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.Flow

/**
 * Repository 基类：给子类提供四个出口，把"一次调用"收敛成 [ResultStatus]。
 *
 * 它只做三件事，别的都不做：
 * 1. 异常 → [ResultStatus.Failure]（用注入的 [mapper]，默认 [DefaultExceptionMapper]）；
 * 2. 按 [retryPolicy] 重试（为 null 时不重试）；
 * 3. 业务成功但没数据 → [ResultStatus.Empty]（由 `isEmpty` 谓词判定）。
 *
 * 用法：
 * ```
 * class OrderRepo(private val client: HttpClient) :
 *     Repository(KtorExceptionMapper, RetryPolicy(maxAttempts = 3)) {
 *
 *     suspend fun detail(id: Long): ResultStatus<Order> =
 *         request { client.apiCall { url("/orders/$id") } }
 *
 *     suspend fun list(): Flow<ResultStatus<List<Order>>> =
 *         cacheThenRemote(
 *             fromCache = { db.orders() },
 *             fromRemote = { client.apiCall { url("/orders") } },
 *             writeCache = { db.saveOrders(it) },
 *             isEmpty = { it.isEmpty() },
 *         )
 * }
 * ```
 *
 * @param mapper 异常映射策略。网络层用 `KtorExceptionMapper`，本地库用默认的。
 * @param retryPolicy 重试策略；null 表示不重试（写操作、幂等性没保证的接口建议给 null）。
 */
abstract class Repository(
    protected val mapper: ExceptionMapper = DefaultExceptionMapper,
    protected val retryPolicy: RetryPolicy? = null,
) {

    /**
     * 跑一个返回信封的接口。
     *
     * @param isEmpty 判定"成功但无数据"的谓词，命中返回 [ResultStatus.Empty]。
     * @param call 真正的请求，通常就是 `client.apiCall { ... }`。
     */
    protected suspend fun <T> request(
        isEmpty: (T) -> Boolean = { false },
        call: suspend () -> ApiResponse<T>,
    ): ResultStatus<T> = dispatch { safeCall(mapper, isEmpty, call) }

    /** 跑一个返回裸值的接口（第三方接口、老接口没有信封）。 */
    protected suspend fun <T> requestValue(
        call: suspend () -> T,
    ): ResultStatus<T> = dispatch { safeCallValue(mapper, call) }

    /** 直接透传一个已经返回 [ResultStatus] 的调用，仅补上重试。 */
    protected suspend fun <T> requestStatus(
        block: suspend () -> ResultStatus<T>,
    ): ResultStatus<T> = dispatch(block)

    /**
     * 缓存优先 + 远端刷新，复用本 Repository 配置的 [mapper]。语义见顶层同名函数。
     *
     * 这里用全限定名调用顶层函数，否则会解析成这个成员自己（无限递归）。
     */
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

    /** 统一出口：所有分支都从这里过一遍重试策略。 */
    private suspend fun <T> dispatch(block: suspend () -> ResultStatus<T>): ResultStatus<T> {
        val policy = retryPolicy
        return if (policy == null) block() else retrying(policy, block)
    }
}
