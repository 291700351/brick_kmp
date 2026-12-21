package io.github.lee.brick.kmp.session

import kotlinx.coroutines.flow.StateFlow

/**
 * 一次登录拿到的凭证。
 *
 * `refreshToken` 允许为空：有些后端只发短期 access token，靠 cookie 或重新走 SSO 续期。
 * `userTag` 只是给 UI / 缓存 key 用的标识（用户 id、租户 id），不放昵称头像这类展示数据——
 * 展示数据会变，改一次就得清一次登录态。
 */
data class TokenPair(
    val accessToken: String,
    val refreshToken: String? = null,
    val userTag: String? = null,
)

/**
 * 登录态。
 *
 * 必须有 `Unknown` 这一档：进程起来时 secrets 还没读完，此时既不能说"已登录"也不能说"未登录"，
 * 否则首帧会闪一下登录页再跳回来。
 */
sealed interface SessionState {

    /** 本地状态还没读出来（启动后、[Session.restore] 之前）。 */
    data object Unknown : SessionState

    data object LoggedOut : SessionState

    data class LoggedIn(val userTag: String?) : SessionState
}

/**
 * 登录态的唯一来源：谁拿着 token、谁清 token、UI 该显示哪个页面，都以它为准。
 *
 * 和 `brick_network` 的 `TokenProvider` 是一体的——[SecretSession] 同时实现两者，
 * 这样"请求带什么 token"和"UI 认为登没登录"永远来自同一份状态，不会出现两边不一致。
 */
interface Session {

    val state: StateFlow<SessionState>

    /**
     * 进程启动时读一次本地登录态。
     *
     * 幂等：已经恢复过（`state != Unknown`）就直接返回，避免 Activity 重建、Compose 重组时反复读 Keystore。
     */
    suspend fun restore()

    /** 登录成功：落盘 + 更新状态。 */
    suspend fun login(tokens: TokenPair)

    /** 登出：清 token、清派生缓存（由 [SecretSession] 的 `onCleared` 决定清什么）。 */
    suspend fun logout()
}
