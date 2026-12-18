package io.github.lee.brick.kmp.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResultStatusTest {

    private val error = AppException(code = -401, msg = "登录已过期")

    @Test
    fun dataOnlyOnSuccess() {
        assertEquals("v", ResultStatus.Success("v").data)
        assertNull(ResultStatus.Loading.data)
        assertNull(ResultStatus.Empty.data)
        assertNull(ResultStatus.Failure(error).data)
    }

    @Test
    fun errorOnlyOnFailure() {
        assertEquals(error, ResultStatus.Failure(error).error)
        assertNull(ResultStatus.Success("v").error)
    }

    /** warning 只在 Success 上，纯 Failure 不是 warning——UI 靠这个区分"整屏错误"和"提示条"。 */
    @Test
    fun warningOnlyOnSuccessWithWarning() {
        assertEquals(error, ResultStatus.Success("v", warning = error).warningOrNull)
        assertNull(ResultStatus.Success("v").warningOrNull)
        assertNull(ResultStatus.Failure(error).warningOrNull)
    }

    @Test
    fun stateFlags() {
        assertTrue(ResultStatus.Loading.isLoading)
        assertTrue(ResultStatus.Success(1).isSuccess)
        assertTrue(ResultStatus.Empty.isEmpty)
        assertTrue(ResultStatus.Failure(error).isFailure)
    }

    /** mapData 不能把 warning 吃掉：加载更多时对每页做 map，warning 丢了提示条就不见了。 */
    @Test
    fun mapDataKeepsWarning() {
        val mapped = ResultStatus.Success(1, warning = error).mapData { it.toString() }
        assertEquals("1", mapped.data)
        assertEquals(error, mapped.warningOrNull)
    }

    @Test
    fun mapDataKeepsFailureAndEmpty() {
        assertEquals(error, (ResultStatus.Failure(error) as ResultStatus<Int>).mapData { it + 1 }.error)
        assertTrue((ResultStatus.Empty as ResultStatus<Int>).mapData { it + 1 } is ResultStatus.Empty)
        assertTrue((ResultStatus.Loading as ResultStatus<Int>).mapData { it + 1 } is ResultStatus.Loading)
    }

    /** out T 的意义：Failure/Empty 不携带 T，可以安全地当任意 T 用。 */
    @Test
    fun covariantAllowsUpcast() {
        val status: ResultStatus<String> = ResultStatus.Failure(error)
        assertEquals(error, status.error)
    }
}
