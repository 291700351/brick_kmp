package io.github.lee.kmp.apps.brick.server

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * 服务端的 JSON 配置，刻意和客户端的 `BrickJson` 保持一致。
 *
 * 能不能直接把 `BrickJson` 拿过来用？技术上可以，但它住在 `:brick_network`——那个模块
 * 会把 Ktor **客户端**（连 OkHttp 引擎）一起拖进服务端的 classpath。一个 HTTP 服务端依赖
 * 客户端传输层是纯粹的方向错误，所以这里重写这 4 个开关，并在测试里断言两边的行为一致。
 */
val ServerJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

/**
 * 成功响应：`{code:0, msg:"ok", data:{...}}`。
 *
 * 信封是 `brick_foundation` 里那个 `ApiResponse`——**前后端同一份定义**，
 * 字段名（尤其 `msg` 这个 `@SerialName` 映射）不可能各写一套而漂移。
 */
suspend inline fun <reified T : Any> ApplicationCall.respondOk(data: T) =
    respond(ApiResponse(code = ApiResponse.SUCCESS_CODE, message = "ok", data = data))

/**
 * 业务失败：HTTP 200 + 非 0 业务码。
 *
 * 客户端 `apiCall` 只看 HTTP 状态决定成败，业务码交给 `ApiResponse.checkOk()` 抛
 * `AppException(code, msg)`，所以"账号密码错"必须走这条，不能回 401（否则会被当成需要刷新）。
 */
suspend fun ApplicationCall.respondBiz(code: Int, message: String) =
    respond(ApiResponse<JsonElement?>(code = code, message = message, data = null))

/** 业务失败 + 指定状态码：refresh 被拒（401）这类"既是传输层也是业务语义"的场景用它。 */
suspend fun ApplicationCall.respondBiz(
    status: HttpStatusCode,
    code: Int,
    message: String,
) = respond(status, ApiResponse<JsonElement?>(code = code, message = message, data = null))

/**
 * 传输层失败：HTTP 非 2xx + 信封。
 *
 * body 里仍然给信封，是为了让客户端的 `requireHttpSuccess` 能从 `msg` 里取出人话
 * （它优先读后端 msg，读不到才回落到内置文案）。`code` 用 `-HTTP状态码`，
 * 和客户端 `AppException` 的约定对上（401 → -401）。
 */
suspend fun ApplicationCall.respondError(
    status: HttpStatusCode,
    message: String,
    code: Int = -status.value,
) = respond(status, ApiResponse<JsonElement?>(code = code, message = message, data = null))
