package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.network.auth.TokenProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BrickAuthTest {

    private class FakeTokens(
        var token: String? = "old",
        private val canRefresh: Boolean = true,
    ) : TokenProvider {
        var refreshCount = 0
            private set

        override suspend fun accessToken(): String? = token

        override suspend fun refresh(): Boolean {
            refreshCount++
            delay(10) // 模拟真实网络，让并发请求有机会挤在一起
            if (!canRefresh) return false
            token = "new"
            return true
        }
    }

    /** header 里是旧 token 就 401，新 token 就 200——比按调用次数计数更接近真实服务端。 */
    private fun authEngine() = MockEngine { request ->
        when (request.headers["Authorization"]) {
            "Bearer new" -> respondOk("{}")
            else -> respond("expired", HttpStatusCode.Unauthorized)
        }
    }

    @Test
    fun `请求自动带上 token`() = runTest {
        val engine = MockEngine { request ->
            respondOk(request.headers["Authorization"] ?: "missing")
        }
        val client = createHttpClient(engine = engine, tokenProvider = FakeTokens())
        assertEquals("Bearer old", client.get("https://api.test/x").bodyAsText())
    }

    @Test
    fun `401 之后刷新并重放`() = runTest {
        val tokens = FakeTokens()
        val client = createHttpClient(engine = authEngine(), tokenProvider = tokens)
        val response = client.get("https://api.test/x")

        assertEquals(200, response.status.value)
        assertEquals(1, tokens.refreshCount)
    }

    @Test
    fun `并发 5 个 401 只刷新一次`() = runTest {
        val tokens = FakeTokens()
        val client = createHttpClient(engine = authEngine(), tokenProvider = tokens)

        val results = (1..5).map { async { client.get("https://api.test/$it").status.value } }.awaitAll()

        assertEquals(List(5) { 200 }, results)
        assertEquals(1, tokens.refreshCount, "并发 401 必须只刷一次，否则旧 refresh token 会把新 token 顶掉")
    }

    @Test
    fun `刷新失败时把 401 原样返回`() = runTest {
        val tokens = FakeTokens(canRefresh = false)
        val client = createHttpClient(engine = authEngine(), tokenProvider = tokens)

        assertEquals(401, client.get("https://api.test/x").status.value)
        assertEquals(1, tokens.refreshCount)
    }
}
