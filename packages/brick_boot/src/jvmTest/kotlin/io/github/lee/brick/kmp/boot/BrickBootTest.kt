package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.AppConfig
import io.github.lee.brick.kmp.config.BuildInfo
import io.ktor.client.HttpClient
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/**
 * 只测装配本身，不测平台探测。
 *
 * 为什么不测 `platformBuildInfo()`：它读的是宿主（Android 的 `PackageManager`、iOS 的 `Info.plist`），
 * 在测试进程里既没有安装包也没有 plist，测出来的只能是 jvm 那份硬编码默认值——
 * 断言"等于 0.1.0"只会把实现细节钉死，不提供任何保护。
 */
class BrickBootTest {

    /** 容器是全局单例：用例之间必须清干净，否则第二个用例会拿到上一个的容器（幂等分支直接返回）。 */
    @BeforeTest
    fun resetKoin() {
        stopKoin()
    }

    @AfterTest
    fun closeClient() {
        // HttpClient 持有线程池与连接池，不关的话测试进程会拖到超时才退出。
        // 用 try/catch 而不是 runCatching：上一个用例可能在装配阶段就失败了，容器里没有 client
        KoinPlatformTools.defaultContext().getOrNull()?.let { koin ->
            val client = try {
                koin.get<HttpClient>()
            } catch (_: Exception) {
                null
            }
            client?.close()
        }
        stopKoin()
    }

    @Test
    fun `装配出 BuildInfo AppConfig 与 HttpClient`() {
        val koin = brickStart(baseUrl = "https://api.example.com/")

        // 尾斜杠在构造时被吃掉：这一条同时验证了 boot 没有把 baseUrl 原样传下去
        assertEquals("https://api.example.com", koin.get<AppConfig>().baseUrl)
        koin.get<BuildInfo>()
        koin.get<HttpClient>()
    }

    @Test
    fun `重复启动返回同一个容器，且不覆盖已有配置`() {
        val first = brickStart("https://one.test")
        val second = brickStart("https://two.test")

        assertSame(first, second)
        // 第二次调用没有重新 startKoin，所以配置仍是第一次那份
        assertEquals("https://one.test", first.get<AppConfig>().baseUrl)
    }

    @Test
    fun `App 的 module 在库之后，可以覆盖库的 single`() {
        val koin = brickStart(
            baseUrl = "https://library.test",
            modules = listOf(
                module {
                    // 同名类型后定义覆盖先定义：这是"App 想换 HttpClient / 配置不用改库"的依据
                    single { AppConfig(baseUrl = "https://app.test", buildInfo = get()) }
                },
            ),
        )

        assertEquals("https://app.test", koin.get<AppConfig>().baseUrl)
    }

    @Test
    fun `非法 baseUrl 在启动时就抛，而不是等第一个请求`() {
        // Koin 会把 single 创建时的异常包一层 InstanceCreationException，
        // 所以要看 cause 链里有没有 AppConfig 的 require 抛出的 IllegalArgumentException
        val error = assertFailsWith<Exception> { brickStart("api.example.com") }
        val root = generateSequence(error as Throwable) { it.cause }
            .firstOrNull { it is IllegalArgumentException }

        assertNotNull(root)
    }
}
