package io.github.lee.brick.kmp.db

import kotlinx.coroutines.test.runTest
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EncryptedDatabaseTest {

    // 目录要先建出来：SQLite 只建文件，不会替你建父目录
    private fun tempDir(): String =
        File(System.getProperty("java.io.tmpdir"), "brick-db-" + UUID.randomUUID())
            .apply { mkdirs() }
            .absolutePath

    @Test
    fun `加密库能正常写入读取`() = runTest {
        val dir = tempDir()
        val db = openBrickDatabase(dir, BrickDatabaseConfig("t.db", DatabasePassphrases.random()))
        try {
            // 用 run() 而不是 .getOrThrow()：返回的受影响行数在测试里没意义，
            // 直接 getOrThrow() 会被编译器报 "Unused return value"
            db.run("create table note(id integer primary key, body text not null);")
            db.run("insert into note(id, body) values (1, 'hello');")
            val rows = db.fetchAll("select body from note where id = 1;").getOrThrow()
            assertEquals(1, rows.size)
            assertEquals("hello", rows.rows.first().get("body").asString())
        } finally {
            db.close().getOrThrow()
        }
    }

    @Test
    fun `文件确实被加密`() = runTest {
        val dir = tempDir()
        val db = openBrickDatabase(dir, BrickDatabaseConfig("enc.db", DatabasePassphrases.random()))
        try {
            db.run("create table note(id integer primary key, body text);")
            db.run("insert into note(body) values ('plain-text-marker');")
        } finally {
            db.close().getOrThrow()
        }
        val bytes = File(dir, "enc.db").readBytes()
        // 明文 SQLite 文件开头固定是 "SQLite format 3" 紧跟一个 NUL 字节
        assertFalse(bytes.decodeToString().startsWith("SQLite format 3"), "文件头是明文 SQLite，加密没生效")
        assertFalse(bytes.decodeToString().contains("plain-text-marker"), "明文数据出现在加密库里")
    }

    @Test
    fun `口令错误打不开`() = runTest {
        val dir = tempDir()
        openBrickDatabase(dir, BrickDatabaseConfig("p.db", DatabasePassphrases.random())).let { db ->
            db.run("create table note(id integer primary key, body text);")
            db.close().getOrThrow()
        }
        // 口令错时 sqlx4k 抛 SQLError（code 26, file is not a database），不是 Result.failure
        val failed = runCatching {
            val wrong = openBrickDatabase(dir, BrickDatabaseConfig("p.db", DatabasePassphrases.random()))
            try {
                wrong.fetchAll("select * from note;").getOrThrow()
            } finally {
                // 关不掉也不影响结论：上面那个"读出来了"的失败才是要报告的
                wrong.close()
            }
        }
        assertTrue(failed.isFailure, "错误口令居然读出了数据")
    }

    @Test
    fun `不传口令就是明文库`() = runTest {
        val dir = tempDir()
        val db = openBrickDatabase(dir, BrickDatabaseConfig("plain.db"))
        try {
            db.run("create table t(id integer primary key);")
        } finally {
            db.close().getOrThrow()
        }
        val header = File(dir, "plain.db").readBytes().decodeToString()
        assertTrue(header.startsWith("SQLite format 3"), "不传口令应该是明文库")
    }

    @Test
    fun `迁移按版本执行且可重复调用`() = runTest {
        val dir = tempDir()
        val db = openBrickDatabase(dir, BrickDatabaseConfig("m.db", DatabasePassphrases.random()))
        try {
            val migrations = arrayOf(
                BrickMigration(1, "init_a", "create table a(id integer primary key);"),
                BrickMigration(2, "init_b", "create table b(id integer primary key);"),
            )
            db.applyMigrations(*migrations).getOrThrow()
            db.applyMigrations(*migrations).getOrThrow() // 幂等：已跑过的跳过
            val tables = db.fetchAll("select name from sqlite_master where type = 'table';")
                .getOrThrow()
                .rows.map { it.get("name").asString() }
            assertTrue("a" in tables && "b" in tables, "表没建出来：$tables")
        } finally {
            db.close().getOrThrow()
        }
    }

    @Test
    fun `口令不能含 NUL 字符`() {
        assertFailsWith<IllegalArgumentException> { BrickDatabaseConfig("x.db", "a\u0000b") }
    }
}

/** 执行一条 SQL，失败就抛：测试只关心"能不能跑通"，不关心受影响行数。 */
private suspend fun BrickSql.run(sql: String) {
    execute(sql).exceptionOrNull()?.let { throw it }
}
