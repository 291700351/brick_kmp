package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

//
//import io.github.lee.brick.kmp.foundation.ApiResponse
//import io.github.lee.brick.kmp.foundation.AppException
//import io.github.lee.brick.kmp.foundation.ErrorCode
//import io.ktor.client.HttpClient
//import io.ktor.client.request.HttpRequestBuilder
//import io.ktor.client.request.request
//import io.ktor.client.statement.HttpResponse
//import io.ktor.client.statement.bodyAsText
//import kotlinx.serialization.SerializationException
//import kotlinx.serialization.json.JsonObject
//import kotlinx.serialization.json.contentOrNull
//import kotlinx.serialization.json.intOrNull
//import kotlinx.serialization.json.jsonPrimitive


/** 非 2xx 直接抛 AppException，错误码为 -HTTP状态码，尽量把后端的 msg 带出来。 */
suspend fun HttpResponse.requireHttpSuccess(): HttpResponse {
    val httpCode = status.value
    if (httpCode in 200..299) return this
    val body = runCatching {
        bodyAsText()
    }.getOrNull()
    val remoteMessage = body?.takeIf { it.isNotBlank() }
        ?.let { text -> runCatching { BrickJson.parseToJsonElement(text) }.getOrNull() }
        .let { element ->
            (element as? JsonObject)?.get("msg")?.jsonPrimitive?.contentOrNull
        }
    throw AppException(
        code = -httpCode,
        msg = remoteMessage?.takeIf { it.isNotBlank() } ?: httpMessage(httpCode),
    )
}

/** Response接口：{code, msg, data} → ApiResponse。
 * 空体、格式不符都会落成明确的错误码。
 */
suspend inline fun <reified T> HttpClient.apiCall(
    crossinline block: HttpRequestBuilder.() -> Unit = {},
): ApiResponse<T> {
    val response = request { block() }.requireHttpSuccess()
    val body = response.bodyAsText()
    if (body.isBlank()) {
        throw AppException(ErrorCode.EMPTY_BODY, "响应体为空 (HTTP ${response.status.value})")
    }
    return try {
        BrickJson.decodeFromString<ApiResponse<T>>(body)
    } catch (e: SerializationException) {
        throw AppException(ErrorCode.SERIALIZATION, "响应结构与 ApiResponse 不符", e)
    } catch (e: IllegalArgumentException) {
        throw AppException(ErrorCode.SERIALIZATION, "响应结构与 ApiResponse 不符", e)
    }

}


/** 写操作：只要 HTTP 2xx 且业务码为 0 就算成功，忽略 data。 */
suspend fun HttpClient.apiOk(
    block: HttpRequestBuilder.() -> Unit = {},
): Unit {
    val response = request { block() }.requireHttpSuccess()
    val text = response.bodyAsText()
    if (text.isBlank()) return

    val element = try {
        BrickJson.parseToJsonElement(text)
    } catch (e: IllegalArgumentException) {
        throw AppException(ErrorCode.SERIALIZATION, "响应不是合法 JSON", e)
    }
    val obj = element as? JsonObject
        ?: throw AppException(ErrorCode.SERIALIZATION, "响应不是 JSON 对象")
    val code = obj["code"]?.jsonPrimitive?.intOrNull
        ?: throw AppException(ErrorCode.SERIALIZATION, "响应缺少 code 字段")
    if (code != ApiResponse.SUCCESS_CODE) {
        throw AppException(
            code,
            obj["msg"]?.jsonPrimitive?.contentOrNull ?: "业务处理失败 (code=$code)"
        )
    }
}


/** 非Response接口：直接反序列化成 T（第三方接口、静态 JSON、数组响应）。 */
suspend inline fun <reified T> HttpClient.apiValue(
    crossinline block: HttpRequestBuilder.() -> Unit = {},
): T {
    val response = request { block() }.requireHttpSuccess()
    val text = response.bodyAsText()
    if (text.isBlank()) {
        throw AppException(ErrorCode.EMPTY_BODY, "响应体为空 (HTTP ${response.status.value})")
    }
    return try {
        BrickJson.decodeFromString<T>(text)
    } catch (e: SerializationException) {
        throw AppException(ErrorCode.SERIALIZATION, "响应结构不符", e)
    } catch (e: IllegalArgumentException) {
        throw AppException(ErrorCode.SERIALIZATION, "响应结构不符", e)
    }
}
