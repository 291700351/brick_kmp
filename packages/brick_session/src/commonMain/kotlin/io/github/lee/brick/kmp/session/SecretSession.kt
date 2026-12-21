package io.github.lee.brick.kmp.session

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.e
import io.github.lee.brick.kmp.log.w
import io.github.lee.brick.kmp.network.auth.TokenProvider
import io.github.lee.brick.kmp.secrets.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 用 `SecretStore` 存 token 的登录态实现，同时就是 `brick_network` 要的 `TokenProvider`。
 *
 * 四个刻意的设计：
 *
 * 1. **内存里留一份 token**。`accessToken()` 每个请求都会被调用，Android 上每次读 secrets 都要过
 *    Keystore 加解密（几十毫秒），首屏十几个请求叠起来就是可见的卡顿。内存副本只在
 *    [login] / [refresh] / [logout] / [restore] 时同步。
 * 2. **刷新单飞**。[BrickAuth] 已经把并发 401 串行化了，但刷新也可能被别的入口触发（定时续期、
 *    收到 push 后主动续），两层各挡一次比"赌上层只调一次"便宜。
 * 3. **刷新失败要分清两种**。见 [RefreshOutcome]：后端明确拒绝就强制登出（否则用户会卡在
 *    "已登录但每个请求 401"的死界面里）；网络不可用只记日志、保留登录态等下次重试。
 * 4. **登出先改状态再删文件**。反过来的话，删完 token 到 UI 跳转之间有一个窗口，
 *    还在飞的请求会带着空 token 去撞后端，刷出一串 401。
 *
 * ```kotlin
 * val session = SecretSession(
 *     secrets = FileSecretStore(dir),                       // 平台各自的 SecretStore
 *     refreshCall = { rt -> api.refresh(rt) },              // 返回 RefreshOutcome，用**不带** BrickAuth 的客户端
 *     onCleared = { cache.clear(); db.close() },            // 登出要清什么，这里一次说清
 * )
 * session.restore()
 * val client = createHttpClient(tokenProvider = session)
 * ```
 */
class SecretSession(
    private val secrets: SecretStore,
    /**
     * 拿 refresh token 换新凭证。**必须返回三态**（[RefreshOutcome]），不要把所有失败压成一种：
     * 只有 [RefreshOutcome.Rejected] 会让这里把用户踢下线。
     *
     * 实现必须用**不带** `BrickAuth` 的客户端：刷新请求自己 401 会再触发刷新，绕成死循环。
     */
    private val refreshCall: suspend (refreshToken: String) -> RefreshOutcome,
    /** 登出时清理派生数据（内存缓存、DataStore、加密库）。默认什么都不做。 */
    private val onCleared: suspend () -> Unit = {},
    /** 存 secrets 时用的 key 前缀，一个 App 可以有多套登录态（比如主账号 / 游客）。 */
    private val namespace: String = "brick.session",
) : Session, TokenProvider {

    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)

    override val state: StateFlow<SessionState> = _state.asStateFlow()

    private val refreshGate = Mutex()

    /** 内存副本；`null` 表示"内存里还没加载"，空 TokenPair 不会出现。 */
    private var cached: TokenPair? = null

    private val accessKey = "$namespace.access"

    private val refreshKey = "$namespace.refresh"

    private val userKey = "$namespace.user"

    override suspend fun restore() {
        if (_state.value != SessionState.Unknown) return
        val tokens = try {
            readFromSecrets()
        } catch (e: IllegalStateException) {
            // Keystore 密钥失效：密文再也解不开。这不是"没登录过"，但也没法继续用，只能当未登录，
            // 且**不删**文件——留着让用户重新登录覆盖，比静默清掉更容易排查。
            BrickLog.e(TAG, "读取本地登录态失败，按未登录处理", e)
            null
        }
        if (tokens == null) {
            _state.value = SessionState.LoggedOut(LogoutReason.NONE)
        } else {
            cached = tokens
            _state.value = SessionState.LoggedIn(tokens.userTag)
            BrickLog.addSecret(tokens.accessToken)
            tokens.refreshToken?.let(BrickLog::addSecret)
        }
    }

    override suspend fun login(tokens: TokenPair) {
        // 先落盘再改状态：状态一变 UI 就可能立刻发请求，此时 token 必须已经在 secrets 里
        secrets.putString(accessKey, tokens.accessToken)
        tokens.refreshToken?.let { secrets.putString(refreshKey, it) } ?: secrets.remove(refreshKey)
        tokens.userTag?.let { secrets.putString(userKey, it) } ?: secrets.remove(userKey)

        cached = tokens
        BrickLog.addSecret(tokens.accessToken)
        tokens.refreshToken?.let(BrickLog::addSecret)
        _state.value = SessionState.LoggedIn(tokens.userTag)
    }

    override suspend fun logout() = clear(LogoutReason.USER)

    override suspend fun expire(reason: LogoutReason) = clear(reason)

    override suspend fun accessToken(): String? = currentToken()?.accessToken

    /**
     * 刷新。返回值给 [BrickAuth] 决定"要不要重放请求"：
     *
     * - `true`：拿到新 token（或者是别的协程刚刷完），可以重放；
     * - `false`：这次没刷成。业务侧会拿到原始 401；如果原因是 [RefreshOutcome.Rejected]，
     *   此时状态已经变成 [SessionState.LoggedOut]（reason = [LogoutReason.EXPIRED]），UI 会自动回登录页。
     *
     * 单飞靠"拿进入锁之前的 refresh token 和锁内的比一比"：第一个真的去刷，后面的发现
     * refresh token 已经换了，直接返回成功让请求重放——不重复打后端，也不会拿旧 refresh token
     * 把新凭证顶掉。
     */
    override suspend fun refresh(): Boolean {
        val observed = currentToken()?.refreshToken
        return refreshGate.withLock {
            val current = currentToken() ?: return@withLock false
            val refreshToken = current.refreshToken

            if (refreshToken.isNullOrBlank()) {
                BrickLog.w(TAG, "没有 refresh token，无法续期")
                return@withLock false
            }
            if (observed != null && refreshToken != observed) {
                // 别的协程刚刷完，直接用新 token 重放
                return@withLock true
            }

            when (val outcome = refreshCall(refreshToken)) {
                is RefreshOutcome.Rotated -> {
                    // 复用 login：落盘顺序、状态更新、脱敏登记都在那一处维护，避免两份逻辑漂移
                    login(outcome.tokens)
                    true
                }

                RefreshOutcome.Rejected -> {
                    // 凭证真的没了：留着登录态只会让后面每个请求都 401，用户看到一个"什么都点不动"的主界面
                    BrickLog.w(TAG, "refresh token 被后端拒绝，强制退出登录")
                    clear(LogoutReason.EXPIRED)
                    false
                }

                RefreshOutcome.Unavailable -> {
                    // 断网 / 超时 / 5xx：不是凭证问题，登出会把"地铁里过个隧道"变成"重新登录"
                    BrickLog.w(TAG, "刷新暂时不可用，保留登录态等下次重试")
                    false
                }
            }
        }
    }

    /**
     * 唯一的清理路径，[logout] / [expire] / 刷新被拒都走它。
     *
     * 顺序不能换：先让 UI 和请求都看到"没有 token"（状态 + 内存副本），再删磁盘，最后清派生数据。
     * 反了会在中间态里拿旧缓存或空 token 去渲染 / 发请求。
     */
    private suspend fun clear(reason: LogoutReason) {
        cached = null
        _state.value = SessionState.LoggedOut(reason)

        secrets.remove(accessKey)
        secrets.remove(refreshKey)
        secrets.remove(userKey)

        onCleared()
    }

    private suspend fun currentToken(): TokenPair? =
        cached ?: readFromSecrets()?.also { cached = it }

    private suspend fun readFromSecrets(): TokenPair? {
        val access = secrets.getString(accessKey)?.takeIf { it.isNotBlank() } ?: return null
        return TokenPair(
            accessToken = access,
            refreshToken = secrets.getString(refreshKey),
            userTag = secrets.getString(userKey),
        )
    }

    private companion object {
        const val TAG = "Session"
    }
}
