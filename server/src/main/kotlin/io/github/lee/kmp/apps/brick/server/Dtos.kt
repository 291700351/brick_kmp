package io.github.lee.kmp.apps.brick.server

import kotlinx.serialization.Serializable

/**
 * 服务端的接口契约。
 *
 * **为什么在这里再写一遍，而不去依赖 `:features/auth` / `:features/demo`**：
 * 那些契约属于 App 的 UI 层，里面会带 `coverUrl` 之类的展示字段和 Compose 依赖；
 * 真后端的契约天然在另一个仓库。两边唯一的共同点是**字段名**，靠接口测试对齐
 * （见 `ApplicationTest`：直接用 App 侧的 JSON 形状发请求、按 App 侧的字段名断言）。
 *
 * 每个字段都给默认值：Kotlin 侧构造方便，反序列化时少一个字段也不会 500（和客户端一个口径）。
 */

@Serializable
data class LoginBody(
    val username: String = "",
    val password: String = "",
)

@Serializable
data class RefreshBody(
    val refreshToken: String = "",
)

/** 登录 / 刷新的响应体，字段名与 App 的 `TokenDto` 一致。 */
@Serializable
data class TokenDto(
    val accessToken: String,
    val refreshToken: String? = null,
    val userTag: String? = null,
)

/** `/auth/me`：证明 token 真的生效。 */
@Serializable
data class MeDto(
    val userTag: String,
    val displayName: String,
    val note: String? = null,
)

@Serializable
data class DemoItemDto(
    val id: String,
    val title: String,
    /**
     * 封面地址。**由服务端拼绝对地址**，不让客户端自己补 baseUrl：
     * 客户端拼的话，换域名 / 走反向代理 / 手机连局域网 IP 时都要改客户端代码。
     */
    val coverUrl: String = "",
)

@Serializable
data class DemoPageDto(
    val items: List<DemoItemDto> = emptyList(),
    /** `null` = 没有下一页。游标是"下一条的偏移量"，不用页码（页码在数据增删时会重复/跳过条目）。 */
    val nextCursor: String? = null,
)
