package io.github.lee.kmp.apps.brick.server

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/**
 * 服务端的会话状态：当前认可的 access / refresh token，以及各自的预算。
 *
 * 为什么要有状态：登录 → 带 token 请求 → 401 → 刷新 → 重放，这条链路每一步都取决于
 * **上一步服务端到底发了什么**。固定返回一段 JSON 只能证明"能解出来"，证明不了刷新是否生效。
 *
 * 为什么全程 `Mutex`：Netty 是多线程跑 handler 的，`accessUsesLeft--` 这种"读-改-写"不加锁
 * 就会在高并发下丢更新——本地演示看不出，一上压测就变成"token 明明还有次数却 401"。
 * 状态少、锁粒度粗，用互斥锁比换原子类型更不容易写错。
 *
 * 注意：**进程内内存**，重启即清空，多实例之间不共享。演示够用；真项目这里要换 Redis 这类共享存储，
 * 否则负载均衡把请求分到另一台实例就会"刚登录就 401"。
 */
class DemoState(private val random: Random = Random.Default) {

    private val gate = Mutex()

    private var accessToken: String? = null
    private var refreshToken: String? = null

    /** 当前 access token 还能被用几次。用完就 401，逼客户端走刷新。 */
    private var accessUsesLeft: Int = 0

    /** 当前这条 refresh 链已经换过几次凭证。超过 [REFRESH_MAX_ROTATIONS] 就当作会话整体过期。 */
    private var refreshRotations: Int = 0

    private var meCalls: Int = 0
    private var sequence: Int = 0

    /** 登录：凭证对就发一对新 token，并把"刷新预算"重置（新会话）。 */
    suspend fun login(username: String, password: String): TokenGrant = gate.withLock {
        if (username != DEMO_USERNAME || password != DEMO_PASSWORD) {
            // 业务失败用 **HTTP 200 + 非 0 业务码**：真后端最常见的样子。
            // 用 401 的话客户端 `BrickAuth` 会以为"该刷新了"，把密码错误当成 token 过期。
            return@withLock TokenGrant.Rejected(
                status = HttpStatusCode.OK,
                code = CODE_BAD_CREDENTIALS,
                message = "账号或密码不对（$DEMO_USERNAME / $DEMO_PASSWORD）",
            )
        }
        refreshRotations = 0
        TokenGrant.Granted(issue())
    }

    /**
     * 刷新：refresh token 一次性，换过即失效。
     *
     * 拒绝一律是 **HTTP 401**：客户端的 `AuthRepository.toRefreshOutcome()` 按 `-401` 判
     * `Rejected` 并强制登出；回 200 + 业务码也能登出（正数 code 同样算 Rejected），
     * 但 401 才是"这个凭证不认了"的标准语义，中间层（网关、CDN）也认这一条。
     */
    suspend fun refresh(presented: String): TokenGrant = gate.withLock {
        // 会话整体过期：真实后端到这里会直接拒绝（refresh token 有绝对有效期，或服务端主动作废），
        // 客户端必须回登录页，而不是拿着一堆换不动的旧凭证继续 401。
        if (refreshRotations >= REFRESH_MAX_ROTATIONS) {
            accessToken = null
            refreshToken = null
            accessUsesLeft = 0
            return@withLock TokenGrant.Rejected(
                status = HttpStatusCode.Unauthorized,
                code = CODE_SESSION_EXPIRED,
                message = "登录已过期，请重新登录",
            )
        }

        if (presented.isBlank() || presented != refreshToken) {
            return@withLock TokenGrant.Rejected(
                status = HttpStatusCode.Unauthorized,
                code = HttpStatusCode.Unauthorized.value,
                message = "refresh token 无效或已被使用",
            )
        }

        refreshRotations++
        TokenGrant.Granted(issue())
    }

    /** `/auth/me`：没有 / 不认 / 用光的 access token 一律 401（401 是客户端刷新的触发条件）。 */
    suspend fun me(authorization: String?): MeOutcome = gate.withLock {
        val token = authorization?.removePrefix(BEARER_PREFIX)?.trim().orEmpty()
        if (token.isEmpty() || token != accessToken || accessUsesLeft <= 0) {
            return@withLock MeOutcome.Unauthorized
        }

        accessUsesLeft--
        meCalls++
        MeOutcome.Ok(
            MeDto(
                userTag = DEMO_USERNAME,
                displayName = "演示账号",
                note = "第 $meCalls 次带 token 调用，这个 token 还能用 $accessUsesLeft 次",
            ),
        )
    }

    /** 发一对新 token，并把旧的作废（旧 access 立刻失效，旧 refresh 也换不动）。 */
    private fun issue(): TokenDto {
        sequence++
        val access = "access-$sequence-${random.nextInt(1000, 10_000)}"
        val refresh = "refresh-$sequence-${random.nextInt(1000, 10_000)}"
        accessToken = access
        refreshToken = refresh
        // 每个 access token 只用 2 次：点第三次「调用 /auth/me」就会撞上 401，
        // 页面上看不出差别，但日志里会出现"401 后已刷新并重放"
        accessUsesLeft = ACCESS_MAX_USES
        return TokenDto(accessToken = access, refreshToken = refresh, userTag = DEMO_USERNAME)
    }

    companion object {
        const val DEMO_USERNAME: String = "demo"
        const val DEMO_PASSWORD: String = "123456"

        /** 业务码：账号或密码错误。正数归后端，与 `AppException.code` 的约定一致。 */
        const val CODE_BAD_CREDENTIALS: Int = 1001

        /** 业务码：会话整体过期。作为 401 的 body code 发出，客户端只按 HTTP 401 分类。 */
        const val CODE_SESSION_EXPIRED: Int = 1002

        private const val ACCESS_MAX_USES: Int = 2

        /** 一条 refresh 链最多换几次。真项目里对应"refresh token 的绝对有效期"。 */
        private const val REFRESH_MAX_ROTATIONS: Int = 2

        private const val BEARER_PREFIX: String = "Bearer "
    }
}

/** 登录 / 刷新的结果。`status` 一起带出来，路由层就不用再判一遍该回 200 还是 401。 */
sealed interface TokenGrant {

    data class Granted(val tokens: TokenDto) : TokenGrant

    data class Rejected(
        val status: HttpStatusCode,
        val code: Int,
        val message: String,
    ) : TokenGrant
}

/** `/auth/me` 的结果。失败只有一种：token 不可用（客户端据此触发刷新）。 */
sealed interface MeOutcome {

    data class Ok(val me: MeDto) : MeOutcome

    data object Unauthorized : MeOutcome
}
