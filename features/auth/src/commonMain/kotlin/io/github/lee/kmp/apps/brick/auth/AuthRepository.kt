package io.github.lee.kmp.apps.brick.auth

import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.mapData
import io.github.lee.brick.kmp.network.KtorExceptionMapper
import io.github.lee.brick.kmp.repository.Repository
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
     * 给 `SecretSession.refreshCall` 用：**返回 null 表示刷新失败**，不返回 [ResultStatus]。
     *
     * 失败时不要抛异常：`SecretSession` 的语义是"刷不动就保持现有登录态，交给业务处理 401"，
     * 抛出去会让 [io.github.lee.brick.kmp.network.auth.BrickAuth] 的刷新链路带异常穿过请求栈。
     */
    suspend fun refreshToken(refreshToken: String): TokenPair? =
        when (val result = request(call = { api.refresh(RefreshRequest(refreshToken)) })) {
            is ResultStatus.Success -> result.data.toTokenPair()
            else -> null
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
