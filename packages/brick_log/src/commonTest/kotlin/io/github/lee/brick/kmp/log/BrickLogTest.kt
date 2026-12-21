package io.github.lee.brick.kmp.log

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrickLogTest {

    private class Recorder : Logger {
        val lines = mutableListOf<String>()
        var lastThrowable: Throwable? = null

        override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
            lines += "${level.name}/$tag: $message"
            lastThrowable = throwable
        }
    }

    @AfterTest
    fun restore() {
        // 全局单例：每个用例结束把实现和脱敏表都还原，避免互相污染
        BrickLog.install(platformLogger(), LogLevel.DEBUG)
        BrickLog.clearSecrets()
    }

    @Test
    fun `install 之后输出走新实现`() {
        val recorder = Recorder()
        BrickLog.install(recorder, LogLevel.DEBUG)
        BrickLog.d("Demo", "hello")
        assertEquals(listOf("DEBUG/Demo: hello"), recorder.lines)
    }

    @Test
    fun `低于阈值的不输出`() {
        val recorder = Recorder()
        BrickLog.install(recorder, LogLevel.WARN)
        BrickLog.d("Demo", "debug 不该出现")
        BrickLog.e("Demo", "error 要出现")
        assertEquals(listOf("ERROR/Demo: error 要出现"), recorder.lines)
    }

    @Test
    fun `登记过的 token 在日志里被打码`() {
        val recorder = Recorder()
        BrickLog.install(recorder, LogLevel.DEBUG)
        BrickLog.addSecret("eyJhbGciOiJIUzI1NiJ9.secret")
        BrickLog.d("Net", "header=eyJhbGciOiJIUzI1NiJ9.secret")
        assertTrue(recorder.lines.single().endsWith("header=***"), recorder.lines.single())
    }

    @Test
    fun `异常 message 也脱敏但 cause 保留`() {
        val recorder = Recorder()
        BrickLog.install(recorder, LogLevel.DEBUG)
        val boom = IllegalStateException("用 sk-live-9f8a7b6c5d4e 打开失败")
        BrickLog.addSecret("sk-live-9f8a7b6c5d4e")
        BrickLog.e("Db", "打开失败", boom)

        val logged = recorder.lastThrowable
        assertTrue(logged is RedactedThrowable)
        assertEquals("用 *** 打开失败", logged.message)
        assertTrue(logged.cause === boom)
    }
}
