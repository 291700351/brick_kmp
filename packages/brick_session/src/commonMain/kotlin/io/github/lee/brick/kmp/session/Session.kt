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
 * 一次续期的结果。**三态而不是"成功/失败"两态**，因为两种失败的处理方式相反：
 *
 * | 结果 | 含义 | `Session` 的反应 |
 * |---|---|---|
 * | [Rotated] | 后端发了新凭证 | 落盘 + 保持 [SessionState.LoggedIn] |
 * | [Rejected] | 后端明确不认这个 refresh token（过期、被异地顶掉、账号禁用） | **强制登出**，[SessionState.LoggedOut.reason] = [LogoutReason.EXPIRED] |
 * | [Unavailable] | 网络断了 / 超时 / 5xx / 服务重启 | **什么都不做**，登录态保留，等下次请求再撞 401 重试 |
 *
 * 把两种失败压成一个"失败"，就必须在"断网把用户踢下线"和"凭证真过期了却卡在死界面"之间二选一，
 * 这两种都是线上事故。区分它们的成本只是多一个分支。
 */
sealed interface RefreshOutcome {

    /** 换到了新凭证。 */
    data class Rotated(val tokens: TokenPair) : RefreshOutcome

    /** 后端明确拒绝：这个 refresh token 不再有效，继续留着登录态只会让每个请求都 401。 */
    data object Rejected : RefreshOutcome

    /** 暂时换不到（网络 / 超时 / 5xx）。**不是**凭证问题，不能据此登出。 */
    data object Unavailable : RefreshOutcome
}

/**
 * 为什么退出登录。
 *
 * 只影响文案（登录页要不要提示"已过期"），不影响清理逻辑——四条路径走的是同一套清理。
 */
enum class LogoutReason {

    /** 启动读完本地状态就是空的：从来没登录过，登出过但已重启。 */
    NONE,

    /** 用户自己点了退出。 */
    USER,

    /** 凭证真的失效了：refresh token 被后端拒绝，系统把人送回登录页。 */
    EXPIRED,

    /** 业务主动踢人：账号在别处登录、被禁用、被改密码，由业务代码调 [Session.expire]。 */
    REVOKED,
}

/**
 * 登录态。
 *
 * 必须有 `Unknown` 这一档：进程起来时 secrets 还没读完，此时既不能说"已登录"也不能说"未登录"，
 * 否则首帧会闪一下登录页再跳回来。
 */
sealed interface SessionState {

    /** 本地状态还没读出来（启动后、[Session.restore] 之前）。 */
    data object Unknown : SessionState

    /**
     * 未登录。
     *
     * @param reason 为什么退出的。登录页据此显示"登录已过期，请重新登录"这类提示；
     *   [LogoutReason.NONE] 表示本来就没登录过，什么都不用说。
     */
    data class LoggedOut(val reason: LogoutReason = LogoutReason.NONE) : SessionState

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

    /** 用户主动登出：清 token、清派生缓存（由 [SecretSession] 的 `onCleared` 决定清什么）。 */
    suspend fun logout()

    /**
     * 强制退出登录：凭证被判失效，或业务要求立刻踢人。
     *
     * 和 [logout] 的清理完全一致，区别只在 [SessionState.LoggedOut.reason]，让登录页能说一句原因。
     * 典型调用点：refresh 被拒（内部自动调，reason = [LogoutReason.EXPIRED]）、
     * 收到"账号在别处登录"的下行消息（reason = [LogoutReason.REVOKED]）。
     */
    suspend fun expire(reason: LogoutReason = LogoutReason.REVOKED)
}
