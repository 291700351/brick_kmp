package io.github.lee.brick.kmp.db

import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * iOS：默认 `Documents/`（会被 iCloud 备份）。
 *
 * 不想让数据库进备份（体积大、还涉及隐私）就换成 `NSLibraryDirectory`，
 * 代价是用户换机时数据不再随之迁移——这是产品决策，不是技术细节。
 */
fun iosDatabaseDirectory(): String {
    val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(url) { "拿不到 iOS Documents 目录" }.path.orEmpty()
}
