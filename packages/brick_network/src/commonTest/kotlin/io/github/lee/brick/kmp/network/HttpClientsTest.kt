package io.github.lee.brick.kmp.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class HttpClientsTest {

    @Test
    fun `换引擎不换配置`() = runTest {
        // 关键点：测试只替换 engine，内容协商 / 超时 / 重试仍是生产那一套
        val client = createHttpClient(
            engine = MockEngine {
                respond(
                    content = """{"ok":true}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        assertEquals("""{"ok":true}""", client.get("http://mock.brick.local/ping").bodyAsText())
    }

    @Test
    fun `每端都有默认引擎`() {
        // 只断言工厂存在：真去 create() 会起线程池，单测里没必要
        assertNotNull(platformHttpEngine)
    }
}
