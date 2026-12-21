package io.github.lee.brick.kmp.log

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RedactorTest {

    @Test
    fun `登记过的值整串替换`() {
        val redactor = Redactor()
        redactor.addSecret("sk-live-9f8a7b6c5d4e")
        assertEquals(
            "token=*** 已保存",
            redactor.redact("token=sk-live-9f8a7b6c5d4e 已保存"),
        )
    }

    @Test
    fun `太短的值不登记`() {
        val redactor = Redactor()
        redactor.addSecret("cn")
        // 短值不脱敏，否则日志里所有 "cn" 都变成 ***
        assertEquals("country=cn", redactor.redact("country=cn"))
    }

    @Test
    fun `Authorization 头只打码 token 本身，保留认证方案`() {
        val redactor = Redactor()
        // 保留 "Bearer" 前缀：日志里还能看出这是哪种认证，token 部分必须是 ***
        assertEquals(
            "Authorization: Bearer ***",
            redactor.redact("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig"),
        )
    }

    @Test
    fun `JSON 里的口令字段打码`() {
        val redactor = Redactor()
        assertEquals(
            """{"user":"a","password":"***"}""",
            redactor.redact("""{"user":"a","password":"hunter2hunter2"}"""),
        )
    }

    @Test
    fun `Cookie 整行打码`() {
        val redactor = Redactor()
        assertEquals("Cookie: ***", redactor.redact("Cookie: sid=abc; theme=dark"))
    }

    @Test
    fun `clearSecrets 之后不再替换`() {
        val redactor = Redactor()
        redactor.addSecret("sk-live-9f8a7b6c5d4e")
        redactor.clearSecrets()
        val text = "sk-live-9f8a7b6c5d4e"
        assertTrue(redactor.redact(text).contains("sk-live-9f8a7b6c5d4e"))
    }
}
