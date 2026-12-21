package io.github.lee.brick.kmp.secrets

import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileSecretStoreTest {

    private fun tempDir(): File = Files.createTempDirectory("brick-secrets").toFile()

    @Test
    fun `存 取 删`() = runTest {
        val dir = tempDir()
        val store = FileSecretStore(dir)
        assertNull(store.getString("db.passphrase"))
        store.putString("db.passphrase", "abc123")
        assertEquals("abc123", store.getString("db.passphrase"))
        store.putString("db.passphrase", "rewritten")
        assertEquals("rewritten", store.getString("db.passphrase"))
        store.remove("db.passphrase")
        assertNull(store.getString("db.passphrase"))
    }

    @Test
    fun `namespace 之间互不可见`() = runTest {
        val dir = tempDir()
        FileSecretStore(dir, "a").putString("k", "from-a")
        assertNull(FileSecretStore(dir, "b").getString("k"))
        assertEquals("from-a", FileSecretStore(dir, "a").getString("k"))
    }

    @Test
    fun `文件权限是 0600`() = runTest {
        val dir = tempDir()
        FileSecretStore(dir).putString("k", "v")
        val perms = Files.getPosixFilePermissions(File(dir, "brick.json").toPath())
        assertFalse(PosixFilePermission.GROUP_READ in perms)
        assertFalse(PosixFilePermission.OTHERS_READ in perms)
        assertTrue(PosixFilePermission.OWNER_READ in perms)
    }
}
