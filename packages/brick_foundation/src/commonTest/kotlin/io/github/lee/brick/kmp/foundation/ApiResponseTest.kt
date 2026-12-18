package io.github.lee.brick.kmp.foundation

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiResponseTest {

    @Serializable
    private data class Payload(val id: Int)

    @Test
    fun successCodeIsZero() {
        assertTrue(ApiResponse<Unit>(code = 0).isSuccess)
        assertFalse(ApiResponse<Unit>(code = 1001).isSuccess)
    }

    /** 线上字段是 `msg`，靠 @SerialName 映射到 message，映射错了整个库都读不到提示语。 */
    @Test
    fun decodesMsgIntoMessage() {
        val decoded = Json.decodeFromString<ApiResponse<Payload>>(
            """{"code":0,"msg":"ok","data":{"id":7}}""",
        )
        assertEquals(0, decoded.code)
        assertEquals("ok", decoded.message)
        assertEquals(7, decoded.data?.id)
    }

    @Test
    fun dataIsOptional() {
        val decoded = Json.decodeFromString<ApiResponse<Payload>>("""{"code":0}""")
        assertNull(decoded.data)
        assertNull(decoded.message)
    }

    @Test
    fun checkOkPassesOnSuccess() {
        ApiResponse(code = 0, data = "x").checkOk()
    }

    /** 业务失败的 code 必须原样带出，不能归一成某个固定值——后面 UI 要按 code 分会话失效/权限不足。 */
    @Test
    fun checkOkThrowsWithOriginalCode() {
        val e = assertFailsWith<AppException> {
            ApiResponse<Unit>(code = 40101, message = "登录已过期").checkOk()
        }
        assertEquals(40101, e.code)
        assertEquals("登录已过期", e.msg)
    }

    @Test
    fun checkOkFallsBackWhenMessageMissing() {
        val e = assertFailsWith<AppException> { ApiResponse<Unit>(code = 500).checkOk() }
        assertEquals("业务处理失败 (code=500)", e.msg)
    }

    @Test
    fun requireDataThrowsOnNullData() {
        val e = assertFailsWith<AppException> { ApiResponse<Payload>(code = 0).requireData() }
        assertEquals(0, e.code)
        assertEquals("响应数据为空 (code=0)", e.msg)
    }

    @Test
    fun requireDataReturnsValue() {
        assertEquals(7, ApiResponse(code = 0, data = Payload(7)).requireData().id)
    }

    @Test
    fun toStatusSuccess() {
        val status = ApiResponse(code = 0, data = "v").toStatus()
        assertTrue(status is ResultStatus.Success)
        assertEquals("v", status.data)
    }

    @Test
    fun toStatusEmptyWhenPredicateMatches() {
        val status = ApiResponse(code = 0, data = emptyList<String>()).toStatus { it.isEmpty() }
        assertTrue(status is ResultStatus.Empty)
    }

    /** toStatus 不抛异常，业务失败要落成 Failure，否则同步回填缓存时会把异常扔到 UI 线程。 */
    @Test
    fun toStatusFailureInsteadOfThrow() {
        val status = ApiResponse<Payload>(code = 1001, message = "失败").toStatus()
        assertTrue(status is ResultStatus.Failure)
        assertEquals(1001, status.error.code)
    }

    @Test
    fun toStatusFailureOnNullData() {
        assertTrue(ApiResponse<Payload>(code = 0).toStatus() is ResultStatus.Failure)
    }
}
