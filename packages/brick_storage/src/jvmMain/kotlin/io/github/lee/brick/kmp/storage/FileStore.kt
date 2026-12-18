package io.github.lee.brick.kmp.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * JVM 实现：一个 key 一个文件，UTF-8 纯文本，原子替换写入。
 *
 * 没用 `java.util.prefs`：它有 8KB 单值上限，一条列表缓存很容易超；
 * 也没用 SharedPreferences 那种 XML，桌面/服务端不需要。
 *
 * 文件名由 key 转义而来（`%` + 两位十六进制），所以不同 key 不会撞名；
 * 转义后超过 100 字符时改用 `sha256` 前 32 位，规避文件名长度上限。
 */
class FileStore(private val dir: File) : KeyValueStore {

    init {
        dir.mkdirs()
    }

    override suspend fun getString(key: String): String? {
        val file = fileFor(key)
        if (!file.isFile) return null
        return runCatching { file.readText() }.getOrNull()
    }

    override suspend fun putString(key: String, value: String) {
        val file = fileFor(key)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(value)
        Files.move(
            tmp.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    override suspend fun remove(key: String) {
        fileFor(key).delete()
    }

    override suspend fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun fileFor(key: String): File = File(dir, fileName(key))

    private fun fileName(key: String): String {
        val escaped = buildString {
            key.forEach { c ->
                if (c.isLetterOrDigit() && c.code < 128 || c == '-' || c == '_' || c == '.') {
                    append(c)
                } else {
                    append('%').append(c.code.toString(16).padStart(2, '0'))
                }
            }
        }
        if (escaped.length <= 100) return "$escaped.txt"
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return "h" + digest.joinToString("") { "%02x".format(it) }.take(32) + ".txt"
    }
}
