package io.github.lee.brick.kmp.session

import io.github.lee.brick.kmp.secrets.SecretStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecretSessionTest {

    /** 内存版 SecretStore：语义与真实实现一致（没存过返回 null，删不存在的不抛）。 */
    private class FakeSecrets(
        private val map: MutableMap<String, String> = mutableMapOf(),
        private val broken: Boolean = false,
    ) : SecretStore {
        val data: Map<String, String> get() = map

        override suspend fun getString(key: String): String? {
            if (broken) throw IllegalStateException("Keystore 密钥已失效")
            return map[key]
        }

        override suspend fun putString(key: String, value: String) {
            map[key] = value
        }

        override suspend fun remove(key: String) {
            map.remove(key)
        }
    }

    /** 永远不会刷新的实现：绝大多数用例不关心刷新，用它把噪音挡掉。 */
    private fun unavailable(): suspend (String) -> RefreshOutcome = { RefreshOutcome.Unavailable }

    @Test
    fun `没存过时 restore 是未登录`() = runTest {
        val session = SecretSession(FakeSecrets(), refreshCall = unavailable())
        assertEquals(SessionState.Unknown, session.state.value)

        session.restore()
        assertEquals(SessionState.LoggedOut(LogoutReason.NONE), session.state.value)
        assertNull(session.accessToken())
    }

    @Test
    fun `login 之后状态与 token 同时就绪`() = runTest {
        val secrets = FakeSecrets()
        val session = SecretSession(secrets, refreshCall = unavailable())

        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertEquals(SessionState.LoggedIn("user-9"), session.state.value)
        assertEquals("access-1", session.accessToken())
        assertEquals("access-1", secrets.data["brick.session.access"])
        assertEquals("refresh-1", secrets.data["brick.session.refresh"])
    }

    @Test
    fun `重启后 restore 恢复登录态`() = runTest {
        val secrets = FakeSecrets()
        SecretSession(secrets, refreshCall = unavailable())
            .login(TokenPair("access-1", "refresh-1", "user-9"))

        // 新实例 = 新进程，内存里什么都没有，只能靠 secrets
        val restarted = SecretSession(secrets, refreshCall = unavailable())
        restarted.restore()

        assertEquals(SessionState.LoggedIn("user-9"), restarted.state.value)
        assertEquals("access-1", restarted.accessToken())
    }

    @Test
    fun `logout 先清状态再清磁盘并回调 onCleared`() = runTest {
        val secrets = FakeSecrets()
        var cleared = false
        var stateWhenCleared: SessionState? = null
        lateinit var session: SecretSession
        session = SecretSession(
            secrets = secrets,
            refreshCall = unavailable(),
            onCleared = {
                cleared = true
                stateWhenCleared = session.state.value
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        session.logout()

        assertEquals(SessionState.LoggedOut(LogoutReason.USER), session.state.value)
        assertNull(session.accessToken())
        assertTrue(secrets.data.isEmpty(), "secrets 必须清空，实际 ${secrets.data}")
        assertTrue(cleared)
        // 清派生数据时状态必须已经是未登录，否则中间态会拿旧缓存渲染
        assertEquals(SessionState.LoggedOut(LogoutReason.USER), stateWhenCleared)
    }

    @Test
    fun `expire 与 logout 的清理一致 只是原因不同`() = runTest {
        val secrets = FakeSecrets()
        var cleared = false
        val session = SecretSession(
            secrets = secrets,
            refreshCall = unavailable(),
            onCleared = { cleared = true },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        session.expire(LogoutReason.REVOKED)

        assertEquals(SessionState.LoggedOut(LogoutReason.REVOKED), session.state.value)
        assertNull(session.accessToken())
        assertTrue(secrets.data.isEmpty(), "secrets 必须清空，实际 ${secrets.data}")
        assertTrue(cleared, "踢人也要清派生数据，否则下一个人能看到上一个人的缓存")
    }

    @Test
    fun `expire 默认原因是被踢`() = runTest {
        val session = SecretSession(FakeSecrets(), refreshCall = unavailable())
        session.login(TokenPair("access-1", "refresh-1"))

        session.expire()

        assertEquals(SessionState.LoggedOut(LogoutReason.REVOKED), session.state.value)
    }

    @Test
    fun `refresh 成功后换 token 并落盘`() = runTest {
        val secrets = FakeSecrets()
        val session = SecretSession(
            secrets,
            refreshCall = { rt ->
                assertEquals("refresh-1", rt)
                RefreshOutcome.Rotated(TokenPair("access-2", "refresh-2", "user-9"))
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertTrue(session.refresh())
        assertEquals("access-2", session.accessToken())
        assertEquals("access-2", secrets.data["brick.session.access"])
        assertEquals("refresh-2", secrets.data["brick.session.refresh"])
        assertEquals(SessionState.LoggedIn("user-9"), session.state.value)
    }

    @Test
    fun `没有 refresh token 时不发请求直接失败`() = runTest {
        var called = false
        val session = SecretSession(
            FakeSecrets(),
            refreshCall = { called = true; RefreshOutcome.Unavailable },
        )
        session.login(TokenPair("access-1", refreshToken = null))

        assertFalse(session.refresh())
        assertFalse(called)
        assertEquals("access-1", session.accessToken())
    }

    @Test
    fun `并发 5 次 refresh 只真的刷一次`() = runTest {
        var calls = 0
        val session = SecretSession(
            FakeSecrets(),
            refreshCall = {
                calls++
                delay(10) // 模拟网络往返，让其它协程有机会排队
                RefreshOutcome.Rotated(TokenPair("access-${calls + 1}", "refresh-${calls + 1}", "user-9"))
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        val results = (1..5).map { async { session.refresh() } }.awaitAll()

        assertEquals(List(5) { true }, results)
        assertEquals(1, calls, "并发刷新必须只打一次后端")
        assertEquals("access-2", session.accessToken())
    }

    @Test
    fun `refresh 暂时不可用时保留登录态`() = runTest {
        val secrets = FakeSecrets()
        val session = SecretSession(secrets, refreshCall = unavailable())
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertFalse(session.refresh())
        assertEquals("access-1", session.accessToken())
        // 断网不等于退出登录：token 还在，状态还是登录中
        assertEquals(SessionState.LoggedIn("user-9"), session.state.value)
        assertEquals("access-1", secrets.data["brick.session.access"])
    }

    @Test
    fun `refresh 被后端拒绝时自动登出并标记 EXPIRED`() = runTest {
        val secrets = FakeSecrets()
        var cleared = false
        val session = SecretSession(
            secrets = secrets,
            refreshCall = { RefreshOutcome.Rejected },
            onCleared = { cleared = true },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertFalse(session.refresh())

        // 这条是本次改动的核心：不能再停在 LoggedIn 让用户对着"每个请求都 401"的主界面
        assertEquals(SessionState.LoggedOut(LogoutReason.EXPIRED), session.state.value)
        assertNull(session.accessToken())
        assertTrue(secrets.data.isEmpty(), "secrets 必须清空，实际 ${secrets.data}")
        assertTrue(cleared)
    }

    @Test
    fun `被拒登出后再次 refresh 不会去打扰后端`() = runTest {
        var calls = 0
        val session = SecretSession(
            FakeSecrets(),
            refreshCall = {
                calls++
                RefreshOutcome.Rejected
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertFalse(session.refresh())
        assertFalse(session.refresh())

        assertEquals(1, calls, "登出后没有 refresh token，不该再发请求")
        assertEquals(SessionState.LoggedOut(LogoutReason.EXPIRED), session.state.value)
    }

    @Test
    fun `secrets 解不开时按未登录处理且不删文件`() = runTest {
        val secrets = FakeSecrets(broken = true)
        val session = SecretSession(secrets, refreshCall = unavailable())

        session.restore()

        assertEquals(SessionState.LoggedOut(LogoutReason.NONE), session.state.value)
    }
}
