package io.github.lee.brick.kmp.file

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.io.readString
import kotlinx.io.writeString

/**
 * 文件操作只有这几件事，全部基于 `kotlinx-io` 的 `SystemFileSystem`——
 * 一份 common 代码跑完 Android / iOS / 桌面，不用为每端写 actual。
 *
 * 浏览器（js / wasmJs）没有等价能力：`FileSystem` 在内存里，刷新就没了。
 * 和 `brick_secrets` 一样，web 侧不提供实现，也不假装提供。
 */

/** 建目录（含父级），已存在不抛。 */
fun Path.ensureDirectory(): Path {
    SystemFileSystem.createDirectories(this, mustCreate = false)
    return this
}

fun Path.exists(): Boolean = SystemFileSystem.exists(this)

/** 文件大小；不存在返回 `null`（和"0 字节"区分开）。 */
fun Path.sizeOrNull(): Long? = SystemFileSystem.metadataOrNull(this)?.size

fun Path.isDirectory(): Boolean = SystemFileSystem.metadataOrNull(this)?.isDirectory == true

/**
 * 原子写：先写 `<path>.tmp`，再 `atomicMove` 覆盖。
 *
 * 直接 `sink(path)` 写到一半被杀进程，留下的是半截文件——JSON 会解析失败、加密库会打不开。
 * `atomicMove` 在同一文件系统内是 rename，要么旧内容要么新内容，不存在中间态。
 *
 * 父目录不存在会自动建：调用方通常只关心"写到哪"，不该还要记得先 mkdir。
 */
fun Path.writeAtomically(bytes: ByteArray) {
    parent?.ensureDirectory()
    val staging = Path("$this.tmp")
    SystemFileSystem.sink(staging, append = false).buffered().use { it.write(bytes) }
    SystemFileSystem.atomicMove(staging, this)
}

fun Path.writeAtomically(text: String) = writeAtomically(text.encodeToByteArray())

/** 不存在返回 `null`；读失败（权限、损坏）照常抛，别把两种情况混成一个。 */
fun Path.readBytesOrNull(): ByteArray? =
    if (!exists()) null else SystemFileSystem.source(this).buffered().use { it.readByteArray() }

fun Path.readTextOrNull(): String? =
    if (!exists()) null else SystemFileSystem.source(this).buffered().use { it.readString() }

/** 删文件；不存在不抛（登出、清缓存这类路径上无所谓）。 */
fun Path.deleteQuietly() {
    SystemFileSystem.delete(this, mustExist = false)
}

/** 递归删：目录先删子项再删自己；文件直接删。 */
fun Path.deleteRecursively() {
    if (isDirectory()) {
        children().forEach { it.deleteRecursively() }
    }
    deleteQuietly()
}

fun Path.children(): List<Path> =
    if (isDirectory()) SystemFileSystem.list(this).toList() else emptyList()

/** 递归统计大小（目录累加子项，文件取 metadata.size）。 */
fun Path.recursiveSize(): Long =
    if (isDirectory()) children().sumOf { it.recursiveSize() } else (sizeOrNull() ?: 0L)

/** 追加写 / 覆盖写的底层出口，给流式场景（下载落盘）用。用完记得 `flush()` + `close()`。 */
fun Path.openSink(append: Boolean = false) = SystemFileSystem.sink(this, append).buffered()

/** `cache` 目录当前占用，缓存设置页要显示的那个数字。 */
fun AppDirs.cacheSize(): Long = cache.recursiveSize()

/**
 * 清空缓存：**只清 `cache` 下的内容，保留 `cache` 根本身**。
 *
 * 连根删掉的话，正在写的下载会拿到"目录不存在"；保留根目录，下一次写入不用重新建。
 */
fun AppDirs.clearCache() {
    cache.children().forEach { it.deleteRecursively() }
}
