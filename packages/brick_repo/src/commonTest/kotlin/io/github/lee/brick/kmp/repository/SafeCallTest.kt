package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class SafeCallTest {

    @Test
    fun successUnwrapsData() = runTest {
        val status = safeCall<List<String>> { ApiResponse(code = 0, data = listOf("a")) }
        assertEquals(listOf("a"), assertIs<ResultStatus.Success<List<String>>>(status).data)
    }

    @Test
    fun businessCodeIsPreserved() = runTest {
        val failure = assertIs<ResultStatus.Failure>(
            safeCall<String> { ApiResponse(code = 10001, message = "token expired") },
        )
        assertEquals(10001, failure.error.code)
        assertEquals("token expired", failure.error.message)
    }

    @Test
    fun nullDataBecomesFailure() = runTest {
        assertEquals(0, assertIs<ResultStatus.Failure>(safeCall<String> { ApiResponse(code = 0, data = null) }).error.code)
    }

    @Test
    fun emptyPredicateMapsToEmpty() = runTest {
        assertIs<ResultStatus.Empty>(
            safeCall(isEmpty = { it.isEmpty() }) { ApiResponse(code = 0, data = emptyList<String>()) },
        )
    }

    @Test
    fun networkExceptionBecomesFailure() = runTest {
        assertEquals(ErrorCode.NETWORK, assertIs<ResultStatus.Failure>(safeCallValue<String> { throw IOException("reset") }).error.code)
    }

    @Test
    fun cancellationIsNeverSwallowed() = runTest {
        assertFailsWith<CancellationException> { safeCallValue<String> { throw CancellationException("cancelled") } }
    }

    @Test
    fun unitCallSucceeds() = runTest {
        assertIs<ResultStatus.Success<Unit>>(safeCallUnit { })
    }
}
