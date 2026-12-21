package io.github.lee.kmp.apps.brick.di

import io.github.lee.brick.kmp.network.brickDefaults
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/**
 * 演示用的 HttpClient：MockEngine + 两页游标数据。
 *
 * 放 di 包里而不是页面里，是因为它**必须**由容器提供 single 实例：
 * `DemoApi` 只声明"我要一个 HttpClient"，谁给的、是真网还是 mock，feature 不关心。
 * 换成真后端时这个文件整个删掉，appModule 里换成平台引擎即可，feature 一行都不用改。
 */
internal fun createMockClient(): HttpClient = HttpClient(MockEngine) {
    brickDefaults() // ContentNegotiation + 超时，和真网络走同一套配置
    engine {
        addHandler { request -> respondDemo(request) }
    }
}

private const val PAGE_ONE: String = """
{"code":0,"msg":"ok","data":{"items":[
  {"id":"1","title":"第一条 · 点我进详情"},
  {"id":"2","title":"第二条 · 再往下拉会加载更多"},
  {"id":"3","title":"第三条"},
  {"id":"4","title":"第三条"},
  {"id":"5","title":"第三条"},
  {"id":"6","title":"第三条"},
  {"id":"7","title":"第三条"},
  {"id":"8","title":"第三条"},
  {"id":"9","title":"第三条"},
  {"id":"10","title":"第三条"},
  {"id":"11","title":"第三条"},
  {"id":"12","title":"第三条"}
],"nextCursor":"2"}}
"""

private const val PAGE_TWO: String = """
{"code":0,"msg":"ok","data":{"items":[
  {"id":"104","title":"第四条 · 第二页"},
  {"id":"105","title":"第五条 · 到底了"}
]}}
"""

/** 游标就是页码：没有 cursor 返回第一页，带 cursor 返回第二页（nextCursor 为空 = 没有更多）。 */
private fun MockRequestHandleScope.respondDemo(request: HttpRequestData) =
    respond(
        content = if (request.url.parameters["cursor"] == null) PAGE_ONE else PAGE_TWO,
        status = HttpStatusCode.OK,
        // apiCall 用 BrickJson 解码，这里必须给 json 的 Content-Type
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )
