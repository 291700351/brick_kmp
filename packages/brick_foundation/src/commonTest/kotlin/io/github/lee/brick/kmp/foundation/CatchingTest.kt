package io.github.lee.brick.kmp.foundation

import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CatchingTest {

    @Test
    fun wrapsSuccess() {
        val status = catching { 42 }
        assertTrue(status is ResultStatus.Success)
        assertEquals(42, status.data)
    }

    @Test
    fun wrapsFailureWithMappedCode() {
        val status = catching<Int> { throw AppException(code = 1001, msg = "boom") }
        assertTrue(status is ResultStatus.Failure)
        assertEquals(1001, status.error.code)
    }

    @Test
    fun mapsUnmappedException() {
        val status = catching<Int> { error("unknown") }
        assertTrue(status is ResultStatus.Failure)
        assertEquals(ErrorCode.UNKNOWN, status.error.code)
    }

    /** 取消必须穿透，不能被 catching 变成 Failure——否则取消语义失效。 */
    @Test
    fun rethrowsCancellation() {
        assertFailsWith<CancellationException> {
            catching<Int> { throw CancellationException("cancel") }
        }
    }
}
