package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.error
import kotlinx.coroutines.delay
import kotlin.math.pow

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

suspend fun <T> retrying(
    policy: RetryPolicy = RetryPolicy(),
    block: suspend () -> ResultStatus<T>,
): ResultStatus<T> {
    var result = block()
    var attempt = 1
    while (attempt < policy.maxAttempts) {
        val failure = result.error ?: return result
        if (!policy.retryWhen(failure)) return result
        delay(policy.delayFor(attempt))
        attempt++
        result = block()
    }
    return result
}
