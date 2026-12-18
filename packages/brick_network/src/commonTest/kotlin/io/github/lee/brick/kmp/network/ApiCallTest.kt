package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@Serializable
data class UserDto(val id: Long, val name: String)

private const val URL = "https://api.test/u"

private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

/** 构造一个可控的 MockEngine 客户端；onRequest 用来数请求次数。 */
private fun mockClient(
    status: HttpStatusCode = HttpStatusCode.OK,
    body: String = "",
    contentType: String = "application/json",
    onRequest: () -> Unit = {},
): HttpClient = HttpClient(
    MockEngine { _ ->
        onRequest()
        respond(body, status, headersOf(HttpHeaders.ContentType, contentType))
    },
) { brickDefaults() }

class ApiCallTest {

    // --- apiCall：信封解码 -------------------------------------------------

    @Test
    fun apiCall_decodesEnvelope() = runTest {
        val client = mockClient(body = """{"code":0,"data":{"id":7,"name":"lee"}}""")

        val envelope = client.apiCall<UserDto> { url(URL) }

        assertEquals(0, envelope.code)
        assertEquals(UserDto(7, "lee"), envelope.data)
        assertEquals(true, envelope.isSuccess)
    }

    @Test
    fun apiCall_businessErrorIsNotThrown() = runTest {
        // 业务码 != 0 是"接口成功返回了失败结果"，不该在传输层抛异常
        val client = mockClient(body = """{"code":10001,"msg":"token expired"}""")

        val envelope = client.apiCall<UserDto> { url(URL) }

        assertEquals(10001, envelope.code)
        assertEquals("token expired", envelope.message)
        assertNull(envelope.data)
    }

    @Test
    fun apiCall_negativeHttpStatusBecomesNegativeCode() = runTest {
        val client = mockClient(status = HttpStatusCode.Unauthorized)

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(-401, e.code, "传输层错误码 = -HTTP 状态码")
        assertEquals("登录已失效，请重新登录", e.msg)
    }

    @Test
    fun apiCall_serverMsgWinsOverDefaultText() = runTest {
        val client = mockClient(
            status = HttpStatusCode.InternalServerError,
            body = """{"code":500,"msg":"db down"}""",
        )

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(-500, e.code)
        assertEquals("db down", e.msg, "非 2xx 要尽量把后端的 msg 带出来")
    }

    @Test
    fun apiCall_htmlGatewayPageIsSerializationError() = runTest {
        // 网关挂了会返回 HTML，不能让它变成"未知错误"
        val client = mockClient(body = "<html>502 Bad Gateway</html>", contentType = "text/html")

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(ErrorCode.SERIALIZATION, e.code)
    }

    @Test
    fun apiCall_blankBodyIsEmptyBody() = runTest {
        val client = mockClient(body = "   ")

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(ErrorCode.EMPTY_BODY, e.code)
    }

    @Test
    fun apiCall_missingCodeFieldIsSerializationError() = runTest {
        val client = mockClient(body = """{"data":{"id":1,"name":"x"}}""")

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(ErrorCode.SERIALIZATION, e.code)
    }

    // --- apiOk：写操作 -----------------------------------------------------

    @Test
    fun apiOk_acceptsNoContent() = runTest {
        val client = mockClient(status = HttpStatusCode.NoContent, body = "")

        client.apiOk { url(URL) }
    }

    @Test
    fun apiOk_acceptsSuccessEnvelope() = runTest {
        val client = mockClient(body = """{"code":0}""")

        client.apiOk { url(URL) }
    }

    @Test
    fun apiOk_rejectsBusinessError() = runTest {
        val client = mockClient(body = """{"code":10002,"msg":"已被占用"}""")

        val e = assertFailsWith<AppException> { client.apiOk { url(URL) } }

        assertEquals(10002, e.code)
        assertEquals("已被占用", e.msg)
    }

    @Test
    fun apiOk_rejectsNonJsonBody() = runTest {
        val client = mockClient(body = "ok")

        val e = assertFailsWith<AppException> { client.apiOk { url(URL) } }

        assertEquals(ErrorCode.SERIALIZATION, e.code)
    }

    // --- apiValue：裸值 ----------------------------------------------------

    @Test
    fun apiValue_decodesRawArray() = runTest {
        val client = mockClient(body = """["a","b"]""")

        assertEquals(listOf("a", "b"), client.apiValue<List<String>> { url(URL) })
    }

    @Test
    fun apiValue_blankBodyIsEmptyBody() = runTest {
        val client = mockClient(body = "")

        val e = assertFailsWith<AppException> { client.apiValue<List<String>> { url(URL) } }

        assertEquals(ErrorCode.EMPTY_BODY, e.code)
    }

    // --- requireHttpSuccess：错误文案兜底 ----------------------------------

    @Test
    fun requireHttpSuccess_fallsBackToLocalizedTextWhenBodyIsEmpty() = runTest {
        val client = mockClient(status = HttpStatusCode.ServiceUnavailable)

        val e = assertFailsWith<AppException> { client.apiCall<UserDto> { url(URL) } }

        assertEquals(-503, e.code)
        assertEquals("服务器开小差了 (HTTP 503)", e.msg)
    }
}
