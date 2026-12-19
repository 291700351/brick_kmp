package io.github.lee.kmp.apps.brick.feature

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.network.apiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.client.request.url

/**
 * 接口定义。**只做三件事**：拼 URL、传参、返回信封。
 *
 * 不在这里判业务码、不在这里 try/catch —— 那是 `Repository` 的事。
 * `baseUrl` 由外部注入，feature 里不写死环境地址。
 */
class DemoApi(
    private val client: HttpClient,
    private val baseUrl: String,
) {

    suspend fun page(cursor: String?, size: Int = 20): ApiResponse<DemoPageDto> = client.apiCall {
        url("$baseUrl/demo/items")
        parameter("size", size)
        if (cursor != null) parameter("cursor", cursor)
    }
}
