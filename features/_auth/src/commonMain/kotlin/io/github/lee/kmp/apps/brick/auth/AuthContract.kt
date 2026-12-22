package io.github.lee.kmp.apps.brick.auth

import kotlinx.serialization.Serializable

/**
 * 登录相关的接口契约，**只放在这个 feature 内部**。
 *
 * 和 `DemoContract` 一样：契约是这几屏的事，提到 `:core` 会让别的 feature 跟着这里的字段变更重编。
 */

/** 登录请求体。后端要 RSA / 验证码时在这里加字段，不要在 ViewModel 里拼 JSON。 */
@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

/**
 * 刷新请求体。
 *
 * 为什么单独一个类型而不是复用 [LoginRequest]：刷新只需要 refresh token，
 * 混用一个类会让"登录必填、刷新不填"的字段看起来都可选。
 */
@Serializable
data class RefreshRequest(
    val refreshToken: String,
)

/** 登录 / 刷新的响应体。`refreshToken` 可空——有的后端只发短期 access token。 */
@Serializable
data class TokenDto(
    val accessToken: String,
    val refreshToken: String? = null,
    val userTag: String? = null,
)

/**
 * `/auth/me` 的响应体：一个需要带 token 才能拿到的接口。
 *
 * 它的用途是**证明 token 真的生效**：没登录时 401，登录后能拿到数据，
 * access token 过期时 `BrickAuth` 会自动刷新一次再重放。
 */
@Serializable
data class MeDto(
    val userTag: String,
    val displayName: String,
    /** 后端说这是第几次被带 token 调到，用来肉眼确认"刷新后确实重放了"。 */
    val note: String? = null,
)
