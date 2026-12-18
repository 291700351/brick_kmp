package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RetryPolicyTest {

    @Test
    fun retriesNetworkFailureUntilSuccess() = runTest {
        var attempts = 0
        val result = retrying(RetryPolicy(maxAttempts = 3)) {
            attempts++
            if (attempts < 3) ResultStatus.Failure(AppException(ErrorCode.NETWORK, "flaky"))
            else ResultStatus.Success("ok")
        }
        assertEquals(3, attempts)
        assertEquals("ok", assertIs<ResultStatus.Success<String>>(result).data)
    }

    @Test
    fun doesNotRetryBusinessFailure() = runTest {
        var attempts = 0
        retrying(RetryPolicy(maxAttempts = 5)) {
            attempts++
            ResultStatus.Failure(AppException(10001, "token expired"))
        }
        assertEquals(1, attempts)
    }

    @Test
    fun givesUpAfterMaxAttempts() = runTest {
        var attempts = 0
        val result = retrying(RetryPolicy(maxAttempts = 4)) {
            attempts++
            ResultStatus.Failure(AppException(ErrorCode.TIMEOUT, "slow"))
        }
        assertEquals(4, attempts)
        assertEquals(ErrorCode.TIMEOUT, assertIs<ResultStatus.Failure>(result).error.code)
    }

    @Test
    fun emptyIsNotRetried() = runTest {
        var attempts = 0
        retrying(RetryPolicy(maxAttempts = 3)) { attempts++; ResultStatus.Empty }
        assertEquals(1, attempts)
    }

    @Test
    fun backoffGrowsAndIsCapped() {
        val policy = RetryPolicy(initialDelayMillis = 300, backoffFactor = 2.0, maxDelayMillis = 1_000)
        assertEquals(300, policy.delayFor(1))
        assertEquals(600, policy.delayFor(2))
        assertEquals(1_000, policy.delayFor(3))
        assertEquals(1_000, policy.delayFor(10))
    }

    @Test
    fun illegalPolicyIsRejected() {
        assertTrue(runCatching { RetryPolicy(maxAttempts = 0) }.exceptionOrNull() is IllegalArgumentException)
    }
}
