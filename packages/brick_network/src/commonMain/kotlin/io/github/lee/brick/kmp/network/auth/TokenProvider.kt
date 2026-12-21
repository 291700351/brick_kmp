package io.github.lee.brick.kmp.network.auth

/**
 * 谁提供 token、谁能刷新它——由业务侧实现，`brick_network` 只负责"用上"和"401 时重放"。
 *
 * 实现建议：把 token 存在 `brick_secrets` 的 `SecretStore` 里，`refresh()` 走一个**不带** BrickAuth 的
 * 裸客户端（否则刷新请求本身 401 会再触发刷新，绕成死循环）。
 */
interface TokenProvider {

    /** 当前可用的 access token，没登录返回 `null`（此时请求不带 Authorization 头）。 */
    suspend fun accessToken(): String?

    /**
     * 刷新 token。
     *
     * `true` = 刷成功了、可以重放原请求；`false` = 刷不动（refresh token 过期 / 服务端拒绝），
     * 原请求把 401 原样返回给调用方，由业务决定去登录页还是弹窗。
     */
    suspend fun refresh(): Boolean
}
