package io.github.lee.brick.kmp.image

import coil3.disk.DiskCache

/**
 * 浏览器没有可写文件系统（IndexedDB 也不是 okio 的 `FileSystem`），所以磁盘缓存恒为 null。
 *
 * Coil 在 web 上还有 HTTP 缓存可以利用，但那走浏览器自己的 fetch 缓存，不由这里配置。
 */
internal actual fun brickDiskCache(directory: String, maxBytes: Long): DiskCache? = null
