package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.error
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds

/**
 * 指数退避重试策略。
 *
 * 默认只重试 [ErrorCode.NETWORK] 和 [ErrorCode.TIMEOUT]——这两类是"换个时机可能就好了"；
 * 401/403/404/业务码重试只会让用户在错误页上多等几秒，还平白多打三次服务器。
 *
 * 第 n 次重试前等待 `initialDelayMillis * backoffFactor^(n-1)`，上限 [maxDelayMillis]：
 * 300ms → 600ms → 1200ms …（默认配置）。
 *
 * @param maxAttempts 含首次请求在内的总次数，至少 1。
 * @param retryWhen 判定某个错误是否值得重试。
 */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 300L,
    val backoffFactor: Double = 2.0,
    val maxDelayMillis: Long = 3_000L,
    val retryWhen: (AppException) -> Boolean = {
        it.code == ErrorCode.NETWORK || it.code == ErrorCode.TIMEOUT
    },
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts 至少为 1，当前 $maxAttempts" }
        require(initialDelayMillis >= 0) { "initialDelayMillis 不能为负" }
        require(backoffFactor >= 1.0) { "backoffFactor 不能小于 1.0，否则退避会缩短" }
    }

    internal fun delayFor(attempt: Int): Long {
        val raw = initialDelayMillis * backoffFactor.pow(attempt - 1)
        return raw.coerceAtMost(maxDelayMillis.toDouble()).toLong()
    }
}

/**
 * 按 [policy] 重试 [block]，直到成功、错误不可重试、或用完次数。
 *
 * 返回值永远是最后一次的结果——失败时带的是最后一次的错误，不是第一次的。
 * 重试间隔真的会 `delay`，不是紧循环连打三次。
 */
suspend fun <T> retrying(
    policy: RetryPolicy = RetryPolicy(),
    block: suspend () -> ResultStatus<T>,
): ResultStatus<T> {
    var result = block()
    var attempt = 1
    while (attempt < policy.maxAttempts) {
        val failure = result.error ?: return result
        if (!policy.retryWhen(failure)) return result
        delay(policy.delayFor(attempt).milliseconds)
        attempt++
        result = block()
    }
    return result
}
