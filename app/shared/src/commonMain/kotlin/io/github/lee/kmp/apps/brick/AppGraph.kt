package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.network.brickDefaults
import io.github.lee.kmp.apps.brick.demo.DemoApi
import io.github.lee.kmp.apps.brick.demo.DemoRepository
import io.github.lee.kmp.apps.brick.demo.DemoViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/**
 * 最小的依赖装配点：一个 `HttpClient`、一个 Repo 工厂。
 *
 * 现在用 **MockEngine** 灌两页假数据，所以 `features/demo` 在五个平台上都能直接跑，
 * 不依赖 `:server` 是否起、也不依赖 Android 模拟器能不能连到宿主机。
 *
 * 换成真网络只改两处：
 * 1. 把 `HttpClient(MockEngine) { ... }` 换成平台引擎，例如
 *    `HttpClient(OkHttp) { brickDefaults() }`（引擎依赖在 androidMain / jvmMain 已就位）；
 * 2. `DemoApi(client, baseUrl)` 的 baseUrl 换成真实地址（Android 模拟器访问宿主用 `10.0.2.2`）。
 *
 * 没有 DI 框架：这里只有两三个对象，手写 `lazy` 比引一个注解处理器更省；
 * 等依赖真正变多（多 feature + 作用域 + 测试替身）再换 Koin 也不迟。
 */
object AppGraph {

    private val client: HttpClient by lazy {
        HttpClient(MockEngine) {
            brickDefaults() // ContentNegotiation + 超时，和真网络走同一套配置
            engine {
                addHandler { request -> respondDemo(request) }
            }
        }
    }

    fun demoViewModel(): DemoViewModel =
        DemoViewModel(DemoRepository(DemoApi(client, baseUrl = "http://mock.brick.local")))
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
