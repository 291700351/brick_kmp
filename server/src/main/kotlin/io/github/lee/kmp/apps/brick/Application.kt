package io.github.lee.kmp.apps.brick

import io.github.lee.kmp.apps.brick.server.DemoState
import io.github.lee.kmp.apps.brick.server.ServerJson
import io.github.lee.kmp.apps.brick.server.authRoutes
import io.github.lee.kmp.apps.brick.server.demoRoutes
import io.github.lee.kmp.apps.brick.server.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import org.slf4j.event.Level

/**
 * 演示后端。
 *
 * 存在的意义**不是**"跑一个 Hello World"，而是把客户端那套约定（信封、401 → 刷新、分页游标、
 * 图片和接口同一个 HttpClient）放到**真 HTTP** 上验证一遍：`MockEngine` 再像真后端，也绕过了
 * 网络栈、序列化协商、CORS、并发这些只在真 socket 上才暴露的东西。
 *
 * 起动：`./gradlew :server:run`（`PORT` 环境变量可改端口，默认 8080）。
 */
fun main() {
    embeddedServer(Netty, port = serverPort(), host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

/**
 * `PORT` 覆盖端口：容器里（Cloud Run / Fly / Render 一类）永远由环境变量指派端口，
 * 写死 8080 的镜像在这些平台上起不来。
 */
private fun serverPort(): Int = System.getenv("PORT")?.toIntOrNull() ?: DEFAULT_PORT

private const val DEFAULT_PORT: Int = 8080

/**
 * 装配整台服务器。
 *
 * `state` 是参数而不是 `Application` 里的全局 val：测试要能每个用例一份干净状态
 * （token 计数、刷新预算都是跨请求累积的，共享状态会让测试互相污染）。
 */
fun Application.module(state: DemoState = DemoState()) {
    // 和客户端**同一套 JSON 配置**：`explicitNulls = false` 这类开关两边不一致时，
    // 会出现"后端发了 data:null、客户端按缺省字段解"这种只在真机上才发现的偏差
    install(ContentNegotiation) { json(ServerJson) }

    // 请求日志：调试移动端时，最想知道的就是"请求到底有没有到服务端"
    install(CallLogging) {
        level = Level.INFO
        // 探活会被负载均衡 / docker healthcheck 反复打，刷屏没有信息量
        filter { !it.request.path().startsWith("/health") }
    }

    /**
     * CORS：web 端（js / wasmJs）跑在浏览器里，页面来源和接口来源不同端口就是跨域。
     *
     * `anyHost()` 只适用于演示：真项目要按环境列白名单，否则等于允许任何站点带着用户凭证打你的接口
     * （这里没有 cookie 凭证，风险小，但仍不该照抄到线上）。
     */
    install(CORS) {
        anyHost()
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Accept)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)
    }

    /**
     * 兜底：任何未捕获异常都回**信封**，而不是 Ktor 默认的 HTML 错误页。
     *
     * 客户端 `apiCall` 只认 `{code,msg,data}`；回 HTML 会让 AppException 落成
     * "响应结构与 ApiResponse 不符"，把真正的原因（比如某处 NPE）彻底埋掉。
     */
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            // 协程取消不是错误，必须原样抛出，否则会把"客户端断开连接"记成 500
            if (cause is CancellationException) throw cause

            val status = if (cause is BadRequestException) {
                HttpStatusCode.BadRequest
            } else {
                HttpStatusCode.InternalServerError
            }
            call.application.log.warn("请求处理失败：${call.request.path()}", cause)
            call.respondError(status = status, message = cause.message ?: status.description)
        }
    }

    routing {
        // 保留脚手架原有的 greet 路由：`core` 的 sayHello 有测试覆盖，顺手当"服务活着"的最小证据
        get("/") { call.respondText(sayHello("Ktor")) }

        // 给容器 / 脚本用的探活：不查任何下游，只证明进程在跑（真项目这里通常再查 DB / 缓存）
        get("/health") { call.respond(mapOf("status" to "ok")) }

        authRoutes(state)
        demoRoutes()
    }
}
