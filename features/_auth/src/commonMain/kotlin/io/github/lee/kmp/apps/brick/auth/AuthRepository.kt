package io.github.lee.kmp.apps.brick.auth

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.mapData
import io.github.lee.brick.kmp.network.KtorExceptionMapper
import io.github.lee.brick.kmp.repository.Repository
import io.github.lee.brick.kmp.session.RefreshOutcome
import io.github.lee.brick.kmp.session.TokenPair

/**
 * 认证仓库：信封 → [ResultStatus]，并把 [TokenDto] 换成 `brick_session` 的 [TokenPair]。
 *
 * 为什么在这里转换而不是让 VM 自己转：`TokenPair` 是 `brick_session` 的类型，
 * feature 的 DTO 是后端的类型，两者改动节奏完全不同。转换只写一次，后端改字段时只动这一行。
 *
 * **`retryPolicy = null`**：登录和刷新都是写操作，超时重试会向后端多要一份凭证，
 * 刷新更容易把 refresh token 顶掉（第二次用同一个旧 token 换，必然失败）。
 */
class AuthRepository(
    private val api: AuthApi,
) : Repository(mapper = KtorExceptionMapper, retryPolicy = null) {

    suspend fun login(username: String, password: String): ResultStatus<TokenPair> =
        request(call = { api.login(LoginRequest(username, password)) })
            .mapData { it.toTokenPair() }

    /**
     * 给 `SecretSession.refreshCall` 用：返回 [RefreshOutcome] 三态，不返回 [ResultStatus]。
     *
     * **不要抛异常**：抛出去会让 [io.github.lee.brick.kmp.network.auth.BrickAuth] 的刷新链路带异常穿过请求栈。
     * 失败必须分类，因为 `SecretSession` 只对 [RefreshOutcome.Rejected] 强制登出——
     * 把断网也报成 Rejected，用户过个隧道就得重新登录。
     */
    suspend fun refreshToken(refreshToken: String): RefreshOutcome =
        when (val result = request(call = { api.refresh(RefreshRequest(refreshToken)) })) {
            is ResultStatus.Success -> RefreshOutcome.Rotated(result.data.toTokenPair())
            is ResultStatus.Failure -> result.error.toRefreshOutcome()
            // Empty：后端 200 但没给凭证，契约问题；Loading 在 Repository 里不会真的发出来。
            // 两种都不像"凭证被拒"，保守留在登录态，等下次 401 再来一遍。
            ResultStatus.Empty, ResultStatus.Loading -> RefreshOutcome.Unavailable
        }

    /** 需要 token 的接口：没登录会被后端 401，`BrickAuth` 刷新一次仍失败就落到 `Failure(code = -401)`。 */
    suspend fun me(): ResultStatus<MeDto> =
        request(call = { api.me() })
}

private fun TokenDto.toTokenPair(): TokenPair = TokenPair(
    accessToken = accessToken,
    refreshToken = refreshToken,
    userTag = userTag,
)

/**
 * 刷新失败往两头分：**只有"后端明确说这个人不该续期"才登出**。
 *
 * 判定依据是 `AppException.code` 的分段约定（见 `brick_foundation`）：
 *
 * | code | 含义 | 归类 |
 * |---|---|---|
 * | `-401` / `-403` | 传输层：refresh token 不认了 / 没权限 | [RefreshOutcome.Rejected] |
 * | 正数 | 后端业务码，说明请求到达了业务逻辑并被拒 | [RefreshOutcome.Rejected] |
 * | `-100..-599` 其它 | 超时前先撞上的 4xx/5xx（502 网关、503 重启、400 契约错） | [RefreshOutcome.Unavailable] |
 * | `-1..-5` | SDK 内部码：网络、超时、序列化、空 body | [RefreshOutcome.Unavailable] |
 *
 * 最后两行是刻意的保守选择：这些情况重试一次多半就好了，把用户踢下线等于把一个可恢复的抖动
 * 变成"重新输密码"。如果后端用某个 200 业务码表示"refresh 失效"（而不是 401），
 * 在这里按 code 补一条 `Rejected` 即可，`brick_session` 不用动。
 */
private fun AppException.toRefreshOutcome(): RefreshOutcome = when {
    code == HTTP_UNAUTHORIZED || code == HTTP_FORBIDDEN -> RefreshOutcome.Rejected
    code > 0 -> RefreshOutcome.Rejected
    else -> RefreshOutcome.Unavailable
}

/** `brick_foundation` 的约定：传输层错误码 = `-HTTP 状态码`。 */
private const val HTTP_UNAUTHORIZED: Int = -401
private const val HTTP_FORBIDDEN: Int = -403
