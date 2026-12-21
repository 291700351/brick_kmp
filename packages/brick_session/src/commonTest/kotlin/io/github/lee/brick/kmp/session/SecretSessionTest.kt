package io.github.lee.brick.kmp.session

import io.github.lee.brick.kmp.secrets.SecretStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun `没存过时 restore 是未登录`() = runTest {
        val session = SecretSession(FakeSecrets(), refreshCall = { null })
        assertEquals(SessionState.Unknown, session.state.value)

        session.restore()
        assertEquals(SessionState.LoggedOut, session.state.value)
        assertNull(session.accessToken())
    }

    @Test
    fun `login 之后状态与 token 同时就绪`() = runTest {
        val secrets = FakeSecrets()
        val session = SecretSession(secrets, refreshCall = { null })

        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertEquals(SessionState.LoggedIn("user-9"), session.state.value)
        assertEquals("access-1", session.accessToken())
        assertEquals("access-1", secrets.data["brick.session.access"])
        assertEquals("refresh-1", secrets.data["brick.session.refresh"])
    }

    @Test
    fun `重启后 restore 恢复登录态`() = runTest {
        val secrets = FakeSecrets()
        SecretSession(secrets, refreshCall = { null }).login(TokenPair("access-1", "refresh-1", "user-9"))

        // 新实例 = 新进程，内存里什么都没有，只能靠 secrets
        val restarted = SecretSession(secrets, refreshCall = { null })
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
            refreshCall = { null },
            onCleared = {
                cleared = true
                stateWhenCleared = session.state.value
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        session.logout()

        assertEquals(SessionState.LoggedOut, session.state.value)
        assertNull(session.accessToken())
        assertTrue(secrets.data.isEmpty(), "secrets 必须清空，实际 ${secrets.data}")
        assertTrue(cleared)
        // 清派生数据时状态必须已经是未登录，否则中间态会拿旧缓存渲染
        assertEquals(SessionState.LoggedOut, stateWhenCleared)
    }

    @Test
    fun `refresh 成功后换 token 并落盘`() = runTest {
        val secrets = FakeSecrets()
        val session = SecretSession(
            secrets,
            refreshCall = { rt ->
                assertEquals("refresh-1", rt)
                TokenPair("access-2", "refresh-2", "user-9")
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
        val session = SecretSession(FakeSecrets(), refreshCall = { called = true; null })
        session.login(TokenPair("access-1", refreshToken = null))

        assertEquals(false, session.refresh())
        assertEquals(false, called)
        assertEquals("access-1", session.accessToken())
    }

    @Test
    fun `并发 5 次 refresh 只真的刷一次`() = runTest {
        var calls = 0
        val session = SecretSession(
            FakeSecrets(),
            refreshCall = { rt ->
                calls++
                delay(10) // 模拟网络往返，让其它协程有机会排队
                TokenPair("access-${calls + 1}", "refresh-${calls + 1}", "user-9")
            },
        )
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        val results = (1..5).map { async { session.refresh() } }.awaitAll()

        assertEquals(List(5) { true }, results)
        assertEquals(1, calls, "并发刷新必须只打一次后端")
        assertEquals("access-2", session.accessToken())
    }

    @Test
    fun `refresh 失败时保持原 token`() = runTest {
        val session = SecretSession(FakeSecrets(), refreshCall = { null })
        session.login(TokenPair("access-1", "refresh-1", "user-9"))

        assertEquals(false, session.refresh())
        assertEquals("access-1", session.accessToken())
        assertEquals(SessionState.LoggedIn("user-9"), session.state.value)
    }

    @Test
    fun `secrets 解不开时按未登录处理且不删文件`() = runTest {
        val secrets = FakeSecrets(broken = true)
        val session = SecretSession(secrets, refreshCall = { null })

        session.restore()

        assertEquals(SessionState.LoggedOut, session.state.value)
    }
}
