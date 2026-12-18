package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.network.KtorExceptionMapper
import io.github.lee.brick.kmp.network.apiCall
import io.github.lee.brick.kmp.network.brickDefaults
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Serializable
private data class ProfileDto(val name: String)

private const val URL = "https://api.test/profile"

private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

/**
 * Repository × ApiCall 的联动测试：验证"传输层错误码 / 重试策略 / ResultStatus 收敛"
 * 这三层拼起来之后行为仍然正确。
 */
class NetworkRepositoryTest {

    private class ProfileRepo(client: HttpClient) :
        Repository(KtorExceptionMapper, RetryPolicy(maxAttempts = 3)) {

        private val c = client

        suspend fun profile(): ResultStatus<ProfileDto> = request {
            c.apiCall<ProfileDto> { url(URL) }
        }
    }

    @Test
    fun unauthorized_isFailureAndNotRetried() = runTest {
        var calls = 0
        val repo = ProfileRepo(
            HttpClient(
                MockEngine {
                    calls++
                    respond("", HttpStatusCode.Unauthorized, jsonHeaders())
                },
            ) { brickDefaults() },
        )

        val failure = assertIs<ResultStatus.Failure>(repo.profile())

        assertEquals(-401, failure.error.code)
        assertEquals(1, calls, "401 是确定性失败，重试只会浪费三倍时间")
    }

    @Test
    fun businessError_surfacesBusinessCode() = runTest {
        val repo = ProfileRepo(
            HttpClient(
                MockEngine { respond("""{"code":10001,"msg":"token expired"}""", HttpStatusCode.OK, jsonHeaders()) },
            ) { brickDefaults() },
        )

        val failure = assertIs<ResultStatus.Failure>(repo.profile())

        assertEquals(10001, failure.error.code)
        assertEquals("token expired", failure.error.msg)
    }

    @Test
    fun timeout_isRetriedUntilSuccess() = runTest {
        var calls = 0
        val repo = ProfileRepo(
            HttpClient(
                MockEngine {
                    calls++
                    if (calls < 3) throw ConnectTimeoutException("connect timeout", null)
                    respond("""{"code":0,"data":{"name":"ok"}}""", HttpStatusCode.OK, jsonHeaders())
                },
            ) { brickDefaults() },
        )

        val success = assertIs<ResultStatus.Success<ProfileDto>>(repo.profile())

        assertEquals("ok", success.data.name)
        assertEquals(3, calls, "TIMEOUT 属于可重试错误，第 3 次成功后应停止")
    }

    @Test
    fun serverError_isNotRetriedByDefaultPolicy() = runTest {
        var calls = 0
        val repo = ProfileRepo(
            HttpClient(
                MockEngine {
                    calls++
                    respond("""{"code":500,"msg":"db down"}""", HttpStatusCode.InternalServerError, jsonHeaders())
                },
            ) { brickDefaults() },
        )

        val failure = assertIs<ResultStatus.Failure>(repo.profile())

        assertEquals(-500, failure.error.code)
        assertEquals(1, calls, "默认 retryWhen 只重试 NETWORK / TIMEOUT，5xx 属于业务侧确定失败")
    }
}
