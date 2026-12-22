package io.github.lee.brick.kmp.db

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 不碰驱动的纯逻辑校验：这些 `require` 是"配错了当场炸"而不是"上线才发现库打不开"的唯一保证，
 * 而且它们必须在**每个平台**都成立，所以放 commonTest 而不是 jvmTest。
 */
class ConfigValidationTest {

    @Test
    fun `fileName 不能为空也不能带目录`() {
        assertFailsWith<IllegalArgumentException> { BrickDatabaseConfig("") }
        assertFailsWith<IllegalArgumentException> { BrickDatabaseConfig("dir/a.db") }
    }

    @Test
    fun `maxConnections 至少为 1`() {
        assertFailsWith<IllegalArgumentException> { BrickDatabaseConfig("a.db", maxConnections = 0) }
    }

    @Test
    fun `口令里的 NUL 会被拒绝`() {
        // SQLCipher 的 PRAGMA key 走 C 字符串，NUL 会截断口令，等于把 32 字节降成前几位
        assertFailsWith<IllegalArgumentException> { BrickDatabaseConfig("a.db", "ab\u0000cd") }
    }

    @Test
    fun `空口令等价于明文库`() {
        assertFalse(BrickDatabaseConfig("a.db").isEncrypted)
        assertFalse(BrickDatabaseConfig("a.db", "").isEncrypted)
        assertTrue(BrickDatabaseConfig("a.db", "secret").isEncrypted)
    }

    @Test
    fun `路径拼接带目录与不带目录都成立`() {
        val config = BrickDatabaseConfig("brick.db")
        assertEquals("/data/app/brick.db", config.pathIn("/data/app"))
        // 结尾带斜杠不该拼出双斜杠
        assertEquals("/data/app/brick.db", config.pathIn("/data/app/"))
        // web 没有目录，只有 OPFS 根下的文件名
        assertEquals("sqlite://brick.db", config.webUrl())
        assertEquals("sqlite:///data/app/brick.db", config.cipherUrl("/data/app"))
    }

    @Test
    fun `迁移版本号从 1 开始且不能带斜杠`() {
        assertFailsWith<IllegalArgumentException> { BrickMigration(0, "init", "select 1;") }
        assertFailsWith<IllegalArgumentException> { BrickMigration(1, "a/b", "select 1;") }
        assertFailsWith<IllegalArgumentException> { BrickMigration(1, "", "select 1;") }
        assertFailsWith<IllegalArgumentException> { BrickMigration(1, "init", " ") }
    }

    @Test
    fun `迁移文件名是 version_name 的形式`() {
        // sqlx4k 按 `<version>_<name>.sql` 排序执行，格式错了会静默乱序
        assertEquals("2_add_ctime.sql", BrickMigration(2, "add_ctime", "select 1;").fileName)
    }
}
