package io.github.lee.brick.kmp.image

import coil3.disk.DiskCache
import okio.Path.Companion.toPath

internal actual fun brickDiskCache(directory: String, maxBytes: Long): DiskCache? =
    DiskCache.Builder()
        .directory(directory.toPath())
        .maxSizeBytes(maxBytes)
        .build()
