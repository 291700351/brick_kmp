package io.github.lee.brick.kmp.file

import kotlinx.io.files.Path
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUserDomainMask

/**
 * iOS 目录。
 *
 * - `files` → `Application Support`：**不能**放 Documents（那里会被 iCloud 备份、也会被用户
 *   在"文件"App 里看到并删掉）；Application Support 是系统给"App 私有数据"的标准位置。
 * - `cache` → `Caches`：系统在空间不足时清，且不备份，符合"可再生"的定义。
 * - `temp` → `NSTemporaryDirectory()`。
 */
fun iosAppDirs(): AppDirs {
    val support = NSSearchPathForDirectoriesInDomains(
        directory = NSApplicationSupportDirectory,
        domainMask = NSUserDomainMask,
        expandTilde = true,
    ).first() as String
    val caches = NSSearchPathForDirectoriesInDomains(
        directory = NSCachesDirectory,
        domainMask = NSUserDomainMask,
        expandTilde = true,
    ).first() as String
    return AppDirs(
        files = Path(support),
        cache = Path(caches),
        temp = Path(NSTemporaryDirectory()),
    ).ensureExists()
}
