package io.github.lee.brick.kmp.file

import kotlinx.io.files.Path
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppDirsTest {

    private fun tempDirs(): AppDirs {
        val root = Files.createTempDirectory("brickfile").toFile()
        return AppDirs(
            files = Path("$root/files"),
            cache = Path("$root/cache"),
            temp = Path("$root/temp"),
        ).ensureExists()
    }

    @Test
    fun `jvmAppDirs 落在用户主目录下并建好三个目录`() {
        val dirs = jvmAppDirs("brick-test")

        val home = System.getProperty("user.home")
        assertTrue(dirs.files.toString().startsWith(home), dirs.files.toString())
        assertTrue(dirs.files.toString().endsWith("/.brick-test/files"), dirs.files.toString())
        assertTrue(dirs.files.exists() && dirs.cache.exists() && dirs.temp.exists())
    }

    @Test
    fun `三个目录各自拼路径`() {
        val dirs = tempDirs()

        assertTrue(dirs.file("db", "app.db").toString().endsWith("/files/db/app.db"))
        assertTrue(dirs.cacheFile("img", "a.png").toString().endsWith("/cache/img/a.png"))
        assertTrue(dirs.tempFile("x.tmp").toString().endsWith("/temp/x.tmp"))
    }

    @Test
    fun `writeAtomically 可读回且不残留临时文件`() {
        val dirs = tempDirs()
        val target = dirs.file("secrets.json")

        target.writeAtomically("""{"k":"v"}""")

        assertEquals("""{"k":"v"}""", target.readTextOrNull())
        assertFalse(Path("$target.tmp").exists(), "临时文件必须被 rename 掉，不能留下")
    }

    @Test
    fun `writeAtomically 自动建父目录`() {
        val dirs = tempDirs()
        val nested = dirs.file("a", "b", "c", "data.bin")

        nested.writeAtomically(byteArrayOf(1, 2, 3))

        assertContentEquals(byteArrayOf(1, 2, 3), nested.readBytesOrNull())
    }

    @Test
    fun `readBytesOrNull 不存在时返回 null`() {
        val dirs = tempDirs()
        assertNull(dirs.file("nope.bin").readBytesOrNull())
    }

    @Test
    fun `recursiveSize 累加多级文件`() {
        val dirs = tempDirs()
        dirs.file("a.bin").writeAtomically(ByteArray(10))
        dirs.file("sub", "b.bin").writeAtomically(ByteArray(5))
        dirs.file("sub", "deep", "c.bin").writeAtomically(ByteArray(2))

        assertEquals(17L, dirs.files.recursiveSize())
    }

    @Test
    fun `clearCache 清内容但保留根目录`() {
        val dirs = tempDirs()
        dirs.cacheFile("a.bin").writeAtomically(ByteArray(4))
        dirs.cacheFile("sub", "b.bin").writeAtomically(ByteArray(6))
        assertEquals(10L, dirs.cacheSize())

        dirs.clearCache()

        assertEquals(0L, dirs.cacheSize())
        assertTrue(dirs.cache.exists(), "缓存根目录要留着，否则正在写的下载会撞'目录不存在'")
    }

    @Test
    fun `deleteRecursively 连子目录一起删`() {
        val dirs = tempDirs()
        val dir = dirs.file("sub")
        dirs.file("sub", "deep", "a.bin").writeAtomically(ByteArray(3))

        dir.deleteRecursively()

        assertFalse(dir.exists())
    }

    @Test
    fun `openSink 追加写`() {
        val dirs = tempDirs()
        val target = dirs.file("log.txt")
        target.writeAtomically("a")

        target.openSink(append = true).use { it.write("b".encodeToByteArray()) }

        assertEquals("ab", target.readTextOrNull())
    }
}
