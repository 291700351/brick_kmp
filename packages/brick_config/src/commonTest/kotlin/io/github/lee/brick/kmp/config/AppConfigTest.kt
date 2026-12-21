package io.github.lee.brick.kmp.config

import io.github.lee.brick.kmp.log.LogLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AppConfigTest {

    private fun config(
        baseUrl: String = "https://api.test",
        isDebug: Boolean = false,
        environment: Environment? = null,
    ): AppConfig {
        val info = BuildInfo(versionName = "1.0.0", versionCode = 1, isDebug = isDebug)
        return if (environment == null) {
            AppConfig(baseUrl = baseUrl, buildInfo = info)
        } else {
            AppConfig(baseUrl = baseUrl, buildInfo = info, environment = environment)
        }
    }

    @Test
    fun `baseUrl 尾斜杠被吃掉`() {
        assertEquals("https://api.test", config("https://api.test/").baseUrl)
        assertEquals("https://api.test", config("https://api.test///").baseUrl)
    }

    @Test
    fun `url 拼接不会出现双斜杠`() {
        val c = config("https://api.test/")

        assertEquals("https://api.test/v1/users", c.url("v1/users"))
        assertEquals("https://api.test/v1/users", c.url("/v1/users"))
        assertEquals("https://api.test/v1/users", c.url("v1", "users"))
        assertEquals("https://api.test/v1/users", c.url("v1/", "/users"))
    }

    @Test
    fun `url 没有路径时就是 baseUrl`() {
        val c = config("https://api.test")
        assertEquals("https://api.test", c.url())
        assertEquals("https://api.test", c.url("", "/"))
    }

    @Test
    fun `baseUrl 必须是绝对地址`() {
        assertFailsWith<IllegalArgumentException> { config("api.test") }
        assertFailsWith<IllegalArgumentException> { config("/api") }
        assertFailsWith<IllegalArgumentException> { config("") }
        assertFailsWith<IllegalArgumentException> { config("ftp://api.test") }
    }

    @Test
    fun `环境默认跟随 isDebug`() {
        assertEquals(Environment.DEBUG, config(isDebug = true).environment)
        assertEquals(Environment.RELEASE, config(isDebug = false).environment)
    }

    @Test
    fun `日志阈值按环境给`() {
        assertEquals(LogLevel.DEBUG, config(isDebug = true).logLevel)
        assertEquals(LogLevel.INFO, config(environment = Environment.STAGING).logLevel)
        assertEquals(LogLevel.WARN, config(environment = Environment.RELEASE).logLevel)
    }

    @Test
    fun `isRelease 只在 release 为真`() {
        assertTrue(config(environment = Environment.RELEASE).isRelease)
        assertTrue(!config(environment = Environment.STAGING).isRelease)
        assertTrue(!config(isDebug = true).isRelease)
    }
}
