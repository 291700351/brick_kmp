package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.kmp.apps.brick.server.DemoPageDto
import io.github.lee.kmp.apps.brick.server.LoginBody
import io.github.lee.kmp.apps.brick.server.MeDto
import io.github.lee.kmp.apps.brick.server.RefreshBody
import io.github.lee.kmp.apps.brick.server.ServerJson
import io.github.lee.kmp.apps.brick.server.TokenDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 接口契约的验收：请求体字段名、信封形状、状态码语义全部按 App 侧的期望写。
 *
 * 为什么值得认真写：App 那边有 `MockEngine` 版本的同一条链路（`app/shared` 的 `DemoBackend`）。
 * 两套实现只要有一处语义漂移——比如"刷新被拒"回 200 而不是 401——App 的自动刷新就会
 * 静默失效，界面上只表现为"点了没反应"，几乎不可能靠手点发现。
 */
class ApplicationTest {

    @Test
    fun rootStillGreets() = testApplication {
        application { module() }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("Hello, Ktor!", response.bodyAsText())
    }

    @Test
    fun healthIsPlainAndCheap() = testApplication {
        application { module() }
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("""{"status":"ok"}""", response.bodyAsText())
    }

    //== 登录 =================================================================

    @Test
    fun loginReturnsTokensInEnvelope() = testApplication {
        application { module() }
        val tokens = apiClient().login("demo", "123456")

        assertEquals(ApiResponse.SUCCESS_CODE, tokens.code)
        assertEquals("ok", tokens.message)
        val data = assertNotNull(tokens.data)
        assertTrue(data.accessToken.startsWith("access-"), data.accessToken)
        assertTrue(assertNotNull(data.refreshToken).startsWith("refresh-"))
        assertEquals("demo", data.userTag)
    }

    @Test
    fun wrongPasswordIsBusinessErrorNotUnauthorized() = testApplication {
        application { module() }
        val response = apiClient().post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(ServerJson.encodeToString(LoginBody("demo", "wrong")))
        }

        // **HTTP 200 + 非 0 业务码**：回 401 会让客户端以为"该刷新了"，把密码错误当成 token 过期
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("1001"), response.bodyAsText())
    }

    @Test
    fun brokenJsonBodyBecomes400Envelope() = testApplication {
        application { module() }
        val response = apiClient().post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        // 错误也必须是信封：客户端 `apiCall` 只认 {code,msg,data}，回 HTML 会把真原因埋掉
        assertTrue(response.bodyAsText().contains("\"code\""), response.bodyAsText())
    }

    @Test
    fun wrongTypedFieldIsCoercedNotRejected() = testApplication {
        application { module() }
        // `coerceInputValues = true`（和客户端 BrickJson 一致）会把类型不符的字段落成默认值，
        // 于是这条请求解成了空账号 → 走到业务失败，而不是 400。
        // 这是刻意的宽容：多端版本不一致时，少一个字段/多一个字段不该直接把请求打成 400。
        val response = apiClient().post("/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":42,"password":"123456"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("1001"), response.bodyAsText())
    }

    //== /auth/me 与刷新预算 ==================================================

    @Test
    fun meWithoutTokenIs401() = testApplication {
        application { module() }
        assertEquals(HttpStatusCode.Unauthorized, apiClient().get("/auth/me").status)
    }

    @Test
    fun accessTokenWorksTwiceThenExpires() = testApplication {
        application { module() }
        val client = apiClient()
        val access = assertNotNull(client.login("demo", "123456").data).accessToken

        repeat(2) { attempt ->
            val response = client.me(access)
            assertEquals(HttpStatusCode.OK, response.status, "第 ${attempt + 1} 次应该成功")
            val me = assertNotNull(ServerJson.decodeFromString<ApiResponse<MeDto>>(response.bodyAsText()).data)
            assertEquals("demo", me.userTag)
        }

        // 第三次撞 401：这是客户端 BrickAuth 触发刷新的**唯一**条件，必须真的是 HTTP 401
        assertEquals(HttpStatusCode.Unauthorized, client.me(access).status)
    }

    @Test
    fun refreshRotatesAndOldRefreshTokenIsRejected() = testApplication {
        application { module() }
        val client = apiClient()
        val first = assertNotNull(client.login("demo", "123456").data)
        val oldRefresh = assertNotNull(first.refreshToken)

        val rotated = client.refresh(oldRefresh)
        assertEquals(HttpStatusCode.OK, rotated.status)
        val fresh = assertNotNull(ServerJson.decodeFromString<ApiResponse<TokenDto>>(rotated.bodyAsText()).data)
        assertTrue(fresh.accessToken != first.accessToken, "刷新必须换掉 access token")

        // refresh token 一次性：拿旧的再刷就该被拒（真后端还会顺手把整个会话踢掉）
        assertEquals(HttpStatusCode.Unauthorized, client.refresh(oldRefresh).status)
    }

    @Test
    fun refreshBudgetExhaustedEndsSession() = testApplication {
        application { module() }
        val client = apiClient()
        var refresh = assertNotNull(client.login("demo", "123456").data).refreshToken

        // 预算 2 次：换两次都能成；第三次明确 401，客户端据此强制登出（reason = EXPIRED）
        repeat(2) {
            val response = client.refresh(assertNotNull(refresh))
            assertEquals(HttpStatusCode.OK, response.status)
            refresh = ServerJson.decodeFromString<ApiResponse<TokenDto>>(response.bodyAsText()).data?.refreshToken
        }

        val exhausted = client.refresh(assertNotNull(refresh))
        assertEquals(HttpStatusCode.Unauthorized, exhausted.status)
        assertTrue(exhausted.bodyAsText().contains("1002"), exhausted.bodyAsText())
    }

    //== 列表与封面 ===========================================================

    @Test
    fun firstPageHasCoversAndCursor() = testApplication {
        application { module() }
        val page = apiClient().page("/demo/items?size=10")

        assertEquals(10, page.items.size)
        assertEquals("10", page.nextCursor)
        assertEquals((1..10).map(Int::toString), page.items.map { it.id })
        // 封面是绝对地址、指向本服务：客户端不该再自己拼 baseUrl
        val cover = page.items.first().coverUrl
        assertTrue(cover.startsWith("http"), cover)
        assertTrue(cover.endsWith("/demo/cover/1.png"), cover)
    }

    @Test
    fun lastPageHasNoCursor() = testApplication {
        application { module() }
        val page = apiClient().page("/demo/items?size=10&cursor=20")

        assertEquals(4, page.items.size, "24 条数据，偏移 20 之后只剩 4 条")
        assertNull(page.nextCursor, "到底了必须给 null，客户端据此停止触底加载")
    }

    @Test
    fun oversizedPageIsClamped() = testApplication {
        application { module() }
        // 没上限的话 ?size=100000 能一次把内存打满，这里断言夹到 50 之后的结果
        assertEquals(24, apiClient().page("/demo/items?size=100000").items.size)
    }

    @Test
    fun coverIsRealPngAndMatchesSharedEncoder() = testApplication {
        application { module() }
        val response = client.get("/demo/cover/7.png")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Image.PNG, response.contentType()?.withoutParameters())

        val bytes = response.body<ByteArray>()
        // PNG 签名：89 50 4E 47 —— 说明出去的真是图片字节，没被 JSON 协商再包一层
        assertEquals(listOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte()), bytes.take(4))
        // 和 App 里 MockEngine 用的是同一个编码器（:core 的 DemoCover）：字节必须完全一致
        assertTrue(bytes.contentEquals(DemoCover.png("7")))
    }

    //== CORS =================================================================

    @Test
    fun preflightIsAnsweredForWebTarget() = testApplication {
        application { module() }
        val response = apiClient().options("/auth/login") {
            header(HttpHeaders.Origin, WEB_ORIGIN)
            header(HttpHeaders.AccessControlRequestMethod, "POST")
            header(HttpHeaders.AccessControlRequestHeaders, "content-type")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        // 少了这个头，浏览器会直接拦掉请求，web 端表现成"点了什么都没发生"。
        // 演示配的是 `anyHost()`，所以回的是通配符 `*`——真项目必须换成白名单：
        // 一旦带上凭证（cookie），`*` 在浏览器里本身就是非法的，等于接口整个不可用。
        assertEquals("*", response.headers[HttpHeaders.AccessControlAllowOrigin])
    }
}

private const val WEB_ORIGIN: String = "http://localhost:8081"

/** 带 JSON 协商的测试客户端：`body<T>()` 靠它，断言错误体时仍用 `bodyAsText()`。 */
private fun ApplicationTestBuilder.apiClient() = createClient {
    install(ContentNegotiation) { json(ServerJson) }
}

private suspend fun HttpClient.login(username: String, password: String): ApiResponse<TokenDto> =
    post("/auth/login") {
        contentType(ContentType.Application.Json)
        setBody(ServerJson.encodeToString(LoginBody(username, password)))
    }.body()

private suspend fun HttpClient.refresh(refreshToken: String): HttpResponse =
    post("/auth/refresh") {
        contentType(ContentType.Application.Json)
        setBody(ServerJson.encodeToString(RefreshBody(refreshToken)))
    }

private suspend fun HttpClient.me(accessToken: String): HttpResponse =
    get("/auth/me") { header(HttpHeaders.Authorization, "Bearer $accessToken") }

private suspend fun HttpClient.page(url: String): DemoPageDto {
    val response = get(url)
    assertEquals(HttpStatusCode.OK, response.status)
    return assertNotNull(ServerJson.decodeFromString<ApiResponse<DemoPageDto>>(response.bodyAsText()).data)
}
