package io.github.lee.kmp.apps.brick.server

import io.github.lee.kmp.apps.brick.DemoCover
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.origin
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * 演示业务两条路由：分页列表 + 封面图。
 *
 * 封面之所以单独一条路由而不是塞进 JSON（base64），是因为**图片必须走真实的图片加载路径**：
 * 只有真 URL + 真字节流，Coil 的网络 fetcher、磁盘缓存、取消（滚动出屏幕）才会真的被执行。
 */
fun Route.demoRoutes() {

    get("/demo/items") {
        // 游标 = 下一条的偏移量。上限 50 是防御性的：没上限的话 ?size=100000 能一次把内存打满
        val offset = call.request.queryParameters["cursor"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val size = (call.request.queryParameters["size"]?.toIntOrNull() ?: DEFAULT_PAGE_SIZE)
            .coerceIn(1, MAX_PAGE_SIZE)

        val end = minOf(offset + size, TOTAL_ITEMS)
        val items = (offset until end).map { index ->
            val id = (index + 1).toString()
            DemoItemDto(
                id = id,
                title = titleOf(index + 1),
                coverUrl = coverUrlOf(call.request.origin.scheme, call.request.origin.serverHost, call.request.origin.serverPort, id),
            )
        }

        // 还有下一条才给游标；到底了给 null，客户端据此停止触底加载
        val nextCursor = end.takeIf { it < TOTAL_ITEMS }?.toString()
        call.respondOk(DemoPageDto(items = items, nextCursor = nextCursor))
    }

    get("/demo/cover/{id}.png") {
        val id = call.parameters["id"]
        if (id.isNullOrBlank()) {
            return@get call.respondError(HttpStatusCode.BadRequest, "缺少封面 id")
        }
        // 任意 id 都能出图（按 id 取色），演示不需要 404 分支；
        // 但真项目这里要防越权：有没有资格看这张图取决于业务，不该由 URL 说了算
        call.respondBytes(DemoCover.png(id), ContentType.Image.PNG)
    }
}

/**
 * 封面绝对地址由**服务端**拼。
 *
 * 为什么要读 `request.origin` 而不是写死 `http://localhost:8080`：手机连局域网 IP、
 * 模拟器用 10.0.2.2、web 用另一个端口时，写死的地址在真机上一律是"图片加载不出来"。
 * 反向代理后面要正确拿到外部域名，需要装 `XForwardedHeaders`（演示没装，因为本地没代理）。
 */
private fun coverUrlOf(scheme: String, host: String, port: Int, id: String): String {
    val defaultPort = (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
    val authority = if (defaultPort) host else "$host:$port"
    return "$scheme://$authority/demo/cover/$id.png"
}

/** 标题带上编号：列表里 24 行逐条滚过去时，看得出"第几条"比"第三条"重复 20 遍有用。 */
private fun titleOf(number: Int): String = "第 $number 条 · 砖墙封面"

private const val TOTAL_ITEMS: Int = 24
private const val DEFAULT_PAGE_SIZE: Int = 10
private const val MAX_PAGE_SIZE: Int = 50
