package io.github.lee.kmp.apps.brick.auth

import io.github.lee.brick.kmp.config.AppConfig
import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.network.apiCall
import io.ktor.client.HttpClient
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

/**
 * 认证接口：**只拼 URL、传参、返回信封**，不判业务码、不 try/catch。
 *
 * **两个客户端是刻意的**：登录 / 刷新必须走**不带** `BrickAuth` 的客户端（刷新请求 401 会再触发刷新，
 * 绕成死循环）；`/auth/me` 必须走带 `BrickAuth` 的客户端（否则请求头上没有 token，永远是 401）。
 * 合成一个客户端就必然要牺牲其中一条，所以两个都传进来。
 *
 * `baseUrl` 从 [AppConfig] 取，feature 里不出现第二份地址。
 */
class AuthApi(
    /** 登录 / 刷新专用：**不带** `BrickAuth`。刷新请求自己 401 会再触发刷新，绕成死循环。 */
    private val authClient: HttpClient,
    /** 普通业务客户端：带 `BrickAuth`，自动加 `Authorization`、401 刷新一次并重放。 */
    private val apiClient: HttpClient,
    private val config: AppConfig,
) {

    suspend fun login(body: LoginRequest): ApiResponse<TokenDto> = authClient.apiCall {
        url(config.url("auth", "login"))
        method = HttpMethod.Post
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    suspend fun refresh(body: RefreshRequest): ApiResponse<TokenDto> = authClient.apiCall {
        url(config.url("auth", "refresh"))
        method = HttpMethod.Post
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    /** 需要带 token 的接口。`BrickAuth` 自动加 `Authorization`，401 时刷新一次并重放。 */
    suspend fun me(): ApiResponse<MeDto> = apiClient.apiCall {
        url(config.url("auth", "me"))
    }
}
