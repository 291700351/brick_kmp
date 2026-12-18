package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.foundation.AppException
import kotlinx.serialization.json.Json


val BrickJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

/** 传输层错误码统一为 -HTTP状态码（401 → -401），与正数业务码天然分开。 */
val AppException.isHttpError: Boolean get() = code in -599..-100

/** 若是传输层错误，取回原始 HTTP 状态码；业务码返回 null。 */
val AppException.httpStatus: Int? get() = if (isHttpError) -code else null

internal fun httpMessage(status: Int): String = when (status) {
    400 -> "请求参数有误"
    401 -> "登录已失效，请重新登录"
    403 -> "没有访问权限"
    404 -> "接口不存在"
    408 -> "请求超时"
    429 -> "请求过于频繁，请稍后再试"
    in 500..599 -> "服务器开小差了 (HTTP $status)"
    else -> "请求失败 (HTTP $status)"
}