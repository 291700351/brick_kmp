package io.github.lee.brick.kmp.secrets

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * JVM 实现：一个 namespace 一个 `0600` 的 JSON 文件，`key → value` 明文存。
 *
 * **这里没有加密，也不假装有。** JVM 没有 OS 级密钥库，能做到的就是"文件权限 + 账户隔离"：
 * 同账户的其他进程、有 sudo 的人照样能读。要真隔离只能接 macOS Keychain / Windows DPAPI，
 * 那是另一个平台维度的事，别把半套加密塞进这一层。
 *
 * 三个实现细节：
 * - 写入走 tmp + `ATOMIC_MOVE`：写到一半断电不会留下半个 JSON，从而不会"口令丢了但库里还有数据"；
 * - 目录 `0700`、文件 `0600`，Windows 上 POSIX 权限不支持，`runCatching` 吞掉（那边靠 ACL，默认也是当前用户）；
 * - 文件存在但不是合法 JSON 时**抛异常**：宁可炸，也不要静默返回空 map 把已有口令覆盖掉。
 */
class FileSecretStore(
    private val directory: File,
    private val namespace: String = "brick",
) : SecretStore {

    private val file: File = File(directory, "$namespace.json")

    override suspend fun getString(key: String): String? = read()[key]

    override suspend fun putString(key: String, value: String) {
        write(read().toMutableMap().apply { put(key, value) })
    }

    override suspend fun remove(key: String) {
        val current = read()
        if (key !in current) return
        write(current.toMutableMap().apply { remove(key) })
    }

    private fun read(): Map<String, String> {
        if (!file.isFile) return emptyMap()
        val text = file.readText()
        if (text.isBlank()) return emptyMap()
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }
            .getOrElse { throw IllegalStateException("$file 不是合法的密钥库格式，请人工检查后再启动", it) }
        return root.mapValues { (_, value) -> value.jsonPrimitive.content }
    }

    private fun write(values: Map<String, String>) {
        directory.mkdirs()
        restrict(directory.toPath(), DIRECTORY_PERMISSIONS)
        val json = buildJsonObject { values.forEach { (k, v) -> put(k, v) } }
        val tmp = File(directory, "$namespace.json.tmp")
        tmp.writeText(json.toString())
        restrict(tmp.toPath(), FILE_PERMISSIONS)
        Files.move(
            tmp.toPath(),
            file.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }

    private fun restrict(path: Path, spec: String) {
        runCatching { Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(spec)) }
    }

    private companion object {
        const val DIRECTORY_PERMISSIONS = "rwx------"
        const val FILE_PERMISSIONS = "rw-------"
    }
}
