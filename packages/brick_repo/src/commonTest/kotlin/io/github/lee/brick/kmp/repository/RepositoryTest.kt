package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RepositoryTest {

    private class DemoRepo(
        mapper: ExceptionMapper = DefaultExceptionMapper,
        policy: RetryPolicy? = null,
    ) : Repository(mapper, policy) {
        suspend fun load(): ResultStatus<String> = request { ApiResponse(code = 0, data = "v") }
        suspend fun raw(): ResultStatus<Int> = requestValue { 42 }
        suspend fun boom(): ResultStatus<String> = request<String> { throw IllegalStateException("受控崩溃") }
        fun feed(cached: String?) = cacheThenRemote(
            fromCache = { cached },
            fromRemote = { ApiResponse(code = 0, data = "fresh") },
        )
    }

    @Test
    fun requestUnwrapsEnvelope() = runTest {
        assertEquals("v", assertIs<ResultStatus.Success<String>>(DemoRepo().load()).data)
    }

    @Test
    fun requestValueReturnsRawValue() = runTest {
        assertEquals(42, assertIs<ResultStatus.Success<Int>>(DemoRepo().raw()).data)
    }

    @Test
    fun defaultMapperHandlesUnknownException() = runTest {
        val failure = assertIs<ResultStatus.Failure>(DemoRepo().boom())
        assertEquals(ErrorCode.UNKNOWN, failure.error.code)
        assertEquals("受控崩溃", failure.error.message)
    }

    @Test
    fun customMapperIsApplied() = runTest {
        val repo = DemoRepo(ExceptionMapper { AppException(9999, "自定义映射") })
        assertEquals(9999, assertIs<ResultStatus.Failure>(repo.boom()).error.code)
    }

    @Test
    fun retryPolicyIsAppliedAtRepositoryLevel() = runTest {
        var attempts = 0
        val repo = object : Repository(retryPolicy = RetryPolicy(maxAttempts = 3)) {
            suspend fun flaky(): ResultStatus<String> = request {
                attempts++
                if (attempts < 3) throw IOException("boom") else ApiResponse(code = 0, data = "ok")
            }
        }
        assertEquals("ok", assertIs<ResultStatus.Success<String>>(repo.flaky()).data)
        assertEquals(3, attempts)
    }

    @Test
    fun memberCacheThenRemoteUsesRepoMapper() = runTest {
        val repo = DemoRepo(ExceptionMapper { AppException(7777, "统一拦截") })
        val emissions = repo.feed(cached = "cached").toList()
        val last = assertIs<ResultStatus.Success<String>>(emissions.last())
        assertTrue(last.data == "fresh" || last.warning?.code == 7777)
    }
}
