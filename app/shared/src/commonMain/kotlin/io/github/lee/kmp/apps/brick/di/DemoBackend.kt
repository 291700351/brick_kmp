package io.github.lee.kmp.apps.brick.di

import io.github.lee.kmp.apps.brick.DemoCover
import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.w
import io.github.lee.brick.kmp.network.BrickJson
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * 假后端：一个对象持有"服务端"的状态（当前 access / refresh token、每个 token 还能用几次）。
 *
 * 为什么要有状态，而不是每个接口各返回一段固定 JSON：
 * 登录 → 带 token 请求 → token 过期 401 → 刷新 → 重放，这条链路的每一步都取决于
 * **上一步服务端到底发了什么**。固定 JSON 只能验证"能解出来"，验不了刷新有没有生效。
 *
 * 两个 HttpClient（裸客户端 / 带 `BrickAuth` 的客户端）共用一个 [DemoBackend] 实例，
 * 所以刷新请求换掉的 token 对业务客户端立刻生效——这正是真实后端的行为。
 *
 * 换真后端时整个文件删掉，`appModule` 改成 `createHttpClient(...)` 即可，feature 一行不用改。
 */
class DemoBackend {

    /** 服务端当前认的 access token；null = 谁都没登录。 */
    private var accessToken: String? = null

    /** 服务端当前认的 refresh token；用它换新凭证，换过即失效。 */
    private var refreshToken: String? = null

    /** 当前 access token 还能被用几次。用完就 401，逼客户端走刷新。 */
    private var accessUsesLeft: Int = 0

    /** 当前这条 refresh 链已经换过几次凭证。超过 [REFRESH_MAX_ROTATIONS] 就当作会话整体过期。 */
    private var refreshRotations: Int = 0

    private var sequence: Int = 0

    /** `/auth/me` 被成功调用的次数，只用于页面上显示"第几次"。 */
    private var meCalls: Int = 0

    suspend fun handle(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData =
        when (val path = request.url.encodedPath) {
            LOGIN_PATH -> login(scope, request)
            REFRESH_PATH -> refresh(scope, request)
            ME_PATH -> me(scope, request)
            ITEMS_PATH -> items(scope, request)
            else -> when {
                path.startsWith(COVER_PATH_PREFIX) -> cover(scope, path)
                else -> scope.respondJson(jsonError(404, "mock 后端没有这个路由：$path"), HttpStatusCode.NotFound)
            }
        }

    //== 三个认证接口 =========================================================

    private suspend fun login(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData {
        val body = when (val parsed = request.decodeBody(MockLoginBody.serializer())) {
            is BodyResult.Parsed -> parsed.value
            // 400 用真的 HTTP 400：`apiCall` 会把后端 msg 原样带进 AppException，
            // 界面就能显示"到底哪儿不对"，而不是一句笼统的"登录失败"
            is BodyResult.Invalid -> return scope.respondJson(
                jsonError(400, "登录请求体不可用：${parsed.reason}"),
                HttpStatusCode.BadRequest,
            )
        }

        if (body.username != DEMO_USERNAME || body.password != DEMO_PASSWORD) {
            // 业务失败用 HTTP 200 + 非 0 code：这才是后端最常见的样子，
            // 用 401 的话 BrickAuth 会以为"该刷新了"，把密码错误当成 token 过期
            return scope.respondJson(jsonError(CODE_BAD_CREDENTIALS, "账号或密码不对（demo / 123456）"))
        }

        val issued = issue()
        refreshRotations = 0 // 新登录 = 新会话，refresh 预算重新给
        return scope.respondJson(
            """{"code":0,"msg":"ok","data":{"accessToken":"${issued.access}",""" +
                """"refreshToken":"${issued.refresh}","userTag":"$DEMO_USERNAME"}}""",
        )
    }

    private suspend fun refresh(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData {
        val body = when (val parsed = request.decodeBody(MockRefreshBody.serializer())) {
            is BodyResult.Parsed -> parsed.value
            is BodyResult.Invalid -> return scope.respondJson(
                jsonError(400, "刷新请求体不可用：${parsed.reason}"),
                HttpStatusCode.BadRequest,
            )
        }

        // 会话整体过期：真实后端到这里会直接拒绝（refresh token 有绝对有效期，或服务端主动作废），
        // 客户端必须回登录页，而不是拿着一堆换不动的旧凭证继续 401。
        // 演示里点「调用 /auth/me」到第 7~8 次就会走到这里。
        if (refreshRotations >= REFRESH_MAX_ROTATIONS) {
            accessToken = null
            refreshToken = null
            accessUsesLeft = 0
            return scope.respondJson(
                jsonError(CODE_SESSION_EXPIRED, "登录已过期，请重新登录"),
                HttpStatusCode.Unauthorized,
            )
        }

        // refresh token 是一次性的：换过之后再拿旧的来，直接 401（真实后端会把整个会话踢掉）
        if (body.refreshToken.isBlank() || body.refreshToken != refreshToken) {
            return scope.respondJson(jsonError(401, "refresh token 无效或已被使用"), HttpStatusCode.Unauthorized)
        }

        refreshRotations++
        val issued = issue()
        return scope.respondJson(
            """{"code":0,"msg":"ok","data":{"accessToken":"${issued.access}",""" +
                """"refreshToken":"${issued.refresh}","userTag":"$DEMO_USERNAME"}}""",
        )
    }

    private fun me(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData {
        val token = request.headers[HttpHeaders.Authorization]
            ?.removePrefix(BEARER_PREFIX)
            ?.trim()
            .orEmpty()

        if (token.isEmpty() || token != accessToken || accessUsesLeft <= 0) {
            // 401 是"刷新"的触发条件，所以过期必须真的是 HTTP 401，不能是 200 + 业务码
            return scope.respondJson(jsonError(401, "access token 已过期"), HttpStatusCode.Unauthorized)
        }

        accessUsesLeft--
        meCalls++
        return scope.respondJson(
            """{"code":0,"msg":"ok","data":{"userTag":"$DEMO_USERNAME",""" +
                """"displayName":"演示账号","note":"第 $meCalls 次带 token 调用，这个 token 还能用 $accessUsesLeft 次"}}""",
        )
    }

    //== 演示列表（原 mock 逻辑保持不变）======================================

    private fun items(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData =
        scope.respondJson(if (request.url.parameters["cursor"] == null) PAGE_ONE else PAGE_TWO)

    /**
     * 演示封面：**图片字节真的从 MockEngine 里出来**，不是本地资源。
     *
     * 这一点是这张补丁的重点：`BrickImageProvider` 拿到的是业务 HttpClient，
     * 所以请求走的是和 `/demo/items` 完全相同的引擎、同样的超时/日志/401 逻辑，
     * 图也真的会进 Coil 的磁盘缓存——换成真后端时只需换 `createHttpClient(...)`，别的都不用动。
     *
     * 不认识的 id 也给一张图（按 id 取色），演示不需要 404 分支。
     * 编码器在 `:core` 的 `DemoCover`，和 `:server` 用的是同一份——两边产出的字节可以逐字节比对。
     */
    private fun cover(scope: MockRequestHandleScope, path: String): HttpResponseData =
        scope.respond(
            content = DemoCover.png(path.removePrefix(COVER_PATH_PREFIX).removeSuffix(PNG_SUFFIX)),
            status = HttpStatusCode.OK,
            // 真实后端这里还会带 Cache-Control / ETag；Coil 只看 body，演示从简
            headers = headersOf(HttpHeaders.ContentType, "image/png"),
        )

    /** 发一对新 token，并把旧的作废。 */
    private fun issue(): Issued {
        sequence++
        val issued = Issued(
            access = "access-$sequence-${Random.nextInt(1000, 9999)}",
            refresh = "refresh-$sequence-${Random.nextInt(1000, 9999)}",
        )
        accessToken = issued.access
        refreshToken = issued.refresh
        // 每个 access token 只用 2 次：点第三次「调用 /auth/me」就会撞上 401，
        // 页面上看不出差别，但日志里会出现 `401 后已刷新并重放`
        accessUsesLeft = ACCESS_MAX_USES
        return issued
    }

    private class Issued(val access: String, val refresh: String)

    @Serializable
    private data class MockLoginBody(
        val username: String = "",
        val password: String = "",
    )

    @Serializable
    private data class MockRefreshBody(
        val refreshToken: String = "",
    )

    companion object {
        const val DEMO_USERNAME: String = "demo"
        const val DEMO_PASSWORD: String = "123456"

        /** 业务码：账号或密码错误。正数归后端，与 `AppException.code` 的约定一致。 */
        const val CODE_BAD_CREDENTIALS: Int = 1001

        /** 业务码：会话整体过期。演示里作为 401 的 `msg` 返回，客户端只按 HTTP 401 分类。 */
        const val CODE_SESSION_EXPIRED: Int = 1002

        private const val ACCESS_MAX_USES: Int = 2

        /** 一条 refresh 链最多换几次。换成真后端时这条限制对应"refresh token 的绝对有效期"。 */
        private const val REFRESH_MAX_ROTATIONS: Int = 2
        private const val BEARER_PREFIX: String = "Bearer "

        private const val LOGIN_PATH: String = "/auth/login"
        private const val REFRESH_PATH: String = "/auth/refresh"
        private const val ME_PATH: String = "/auth/me"
        private const val ITEMS_PATH: String = "/demo/items"
    }
}

/**
 * 请求体的解析结果：**失败要带原因**，不能只返回 null。
 *
 * 之前这里返回 `null`，调用方一律回一句"请求体不是合法 JSON"。空体、Content-Type 不对、
 * 字段类型不符全都混成同一句话，排查时等于没有信息——只能靠改代码加打印。
 */
private sealed interface BodyResult<out T> {
    data class Parsed<T>(val value: T) : BodyResult<T>
    data class Invalid(val reason: String) : BodyResult<Nothing>
}

/**
 * 把请求体读成字节再解码，而不是 `body as? TextContent`。
 *
 * 为什么这么写：`setBody(obj)` 走 `ContentNegotiation` 时确实是 `TextContent`，
 * 但只要有任何一处手写 `setBody(byteArray)`、换了序列化插件、或者引擎/版本把 body 包成
 * `ReadChannelContent`，`as? TextContent` 就变 null，mock 直接回 400——一个"演示后端"
 * 却对**请求体的容器类型**这么挑，是隐患而不是特性。字节是无损的，所有 `OutgoingContent`
 * 都能读，用 Ktor 自带的 [toByteArray]（它连 `WriteChannelContent` 也处理了）。
 *
 * 解不出来时把原因（偏移量/字段名）带回给调用方，并把原文脱敏后写进日志。
 */
private suspend fun <T> HttpRequestData.decodeBody(deserializer: DeserializationStrategy<T>): BodyResult<T> {
    val bytes = body.toByteArray()
    if (bytes.isEmpty()) return BodyResult.Invalid("请求体是空的")

    val text = bytes.decodeToString()
    return try {
        BodyResult.Parsed(BrickJson.decodeFromString(deserializer, text))
    } catch (e: SerializationException) {
        BrickLog.w(TAG, "mock 后端解不出请求体：${e.message}；原文=${text.redacted()}")
        BodyResult.Invalid(e.message?.take(REASON_LIMIT) ?: "不是合法 JSON")
    } catch (e: IllegalArgumentException) {
        // decodeToString 之外的编码问题、超长数字等，BrickJson 也可能抛这个
        BrickLog.w(TAG, "mock 后端解不出请求体：${e.message}；原文=${text.redacted()}")
        BodyResult.Invalid(e.message?.take(REASON_LIMIT) ?: "不是合法 JSON")
    }
}

/**
 * 打日志用：口令和 token 的值换成 `***`。
 *
 * 登录失败恰恰是最需要看请求体的时候，而这时请求体里正好有明文口令——
 * 所以不能简单地把原文打出去，也不能因为怕泄漏就干脆不打。
 */
private fun String.redacted(): String {
    val json = runCatching { BrickJson.parseToJsonElement(this) as? JsonObject }.getOrNull()
        ?: return take(REDACT_PLAIN_LIMIT)
    val masked = JsonObject(
        json.mapValues { (key, value) ->
            if (key in SENSITIVE_KEYS) JsonPrimitive(REDACTED) else value
        },
    )
    return masked.toString()
}

private const val TAG: String = "DemoBackend"

/**
 * 封面路由与地址。
 *
 * 为什么是文件级而不是 `DemoBackend` 的 companion：`PAGE_ONE` / `PAGE_TWO` 是文件级 `val`，
 * 看不见 companion 成员；而"假服务器上的路径"本来就该和那两个响应常量写在一起。
 * 地址前缀直接取 [DEMO_BASE_URL]，宿主换真后端时只改一处，列表里的封面跟着一起换。
 */
private const val COVER_PATH_PREFIX: String = "/demo/cover/"
private const val PNG_SUFFIX: String = ".png"
private val COVER_URL_BASE: String = "$DEMO_BASE_URL$COVER_PATH_PREFIX"
private const val REDACTED: String = "***"
private const val REDACT_PLAIN_LIMIT: Int = 120

/** 解析原因进 UI 前截断：kotlinx 的报错带整段 path，太长会撑爆提示条。 */
private const val REASON_LIMIT: Int = 140
private val SENSITIVE_KEYS: Set<String> = setOf("password", "refreshToken", "accessToken", "token")


/** mock 的响应一律是 JSON：`apiCall` 靠这个头决定用哪个反序列化器。 */
private fun MockRequestHandleScope.respondJson(
    json: String,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(
    content = json,
    status = status,
    headers = headersOf(HttpHeaders.ContentType, "application/json"),
)

/**
 * 统一信封。
 *
 * 为什么不用字符串模板拼：`msg` 里出现一个 `"` 或换行，整段 JSON 就废了，
 * 调用方拿到的是"响应结构与 ApiResponse 不符"，真正的原因被吃掉。
 * 序列化器负责转义，这里只管塞值。
 */
private fun jsonError(code: Int, msg: String): String = buildJsonObject {
    put("code", code)
    put("msg", msg)
    put("data", JsonNull)
}.toString()

private val PAGE_ONE: String = """
{"code":0,"msg":"ok","data":{"items":[
  {"id":"1","title":"第一条 · 点我进详情","coverUrl":"${COVER_URL_BASE}1.png"},
  {"id":"2","title":"第二条 · 再往下拉会加载更多","coverUrl":"${COVER_URL_BASE}2.png"},
  {"id":"3","title":"第三条 · 封面各自不同色","coverUrl":"${COVER_URL_BASE}3.png"},
  {"id":"4","title":"第四条","coverUrl":"${COVER_URL_BASE}4.png"},
  {"id":"5","title":"第五条","coverUrl":"${COVER_URL_BASE}5.png"},
  {"id":"6","title":"第六条","coverUrl":"${COVER_URL_BASE}6.png"},
  {"id":"7","title":"第七条","coverUrl":"${COVER_URL_BASE}7.png"},
  {"id":"8","title":"第八条","coverUrl":"${COVER_URL_BASE}8.png"},
  {"id":"9","title":"第九条","coverUrl":"${COVER_URL_BASE}9.png"},
  {"id":"10","title":"第十条","coverUrl":"${COVER_URL_BASE}10.png"},
  {"id":"11","title":"第十一条","coverUrl":"${COVER_URL_BASE}11.png"},
  {"id":"12","title":"第十二条 · 滚到底会加载第二页","coverUrl":"${COVER_URL_BASE}12.png"}
],"nextCursor":"2"}}
"""

private val PAGE_TWO: String = """
{"code":0,"msg":"ok","data":{"items":[
  {"id":"104","title":"第二页第一条 · 到底了","coverUrl":"${COVER_URL_BASE}104.png"},
  {"id":"105","title":"第二页第二条 · 到底了","coverUrl":"${COVER_URL_BASE}105.png"}
]}}
"""
