package io.github.lee.kmp.apps.brick

import io.github.lee.kmp.apps.brick.demo.DemoRepository
import io.github.lee.kmp.apps.brick.demo.demoModule
import io.github.lee.kmp.apps.brick.di.appModule
import io.ktor.client.HttpClient
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/**
 * 依赖图的兜底测试：Koin 是运行时容器，断了一个 `get()` 编译期不会报。
 *
 * `get<DemoRepository>()` 会把整条链真的建一遍（HttpClient -> DemoApi -> DemoRepository），
 * 少了任何一个定义都会在这里炸，而不是等用户点到那个页面才崩。
 */
class DiGraphTest {

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun koin() = startKoin { modules(appModule, demoModule) }.koin

    @Test
    fun `依赖图能装起来，整条链都能取到`() {
        val koin = koin()
        assertNotNull(koin.get<DemoRepository>(), "DemoRepository 没接上")
        assertNotNull(koin.get<HttpClient>(), "HttpClient 没接上")
    }

    @Test
    fun `single 是同一个实例`() {
        val koin = koin()
        // HttpClient 如果是 factory，每取一次就是新连接池 + 新线程池
        assertSame(koin.get<HttpClient>(), koin.get<HttpClient>())
    }
}
