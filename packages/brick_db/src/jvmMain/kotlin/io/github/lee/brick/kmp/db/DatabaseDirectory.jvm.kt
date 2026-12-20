package io.github.lee.brick.kmp.db

import java.io.File

/**
 * 桌面端默认放 `~/.<appName>/`。
 *
 * 桌面端**没有 OS 级密钥库**：口令只能靠"文件权限 + 操作系统账户隔离"保护。
 * 这是平台限制，不是封装偷懒——想在桌面做真隔离，得自己接 Keychain（macOS）/ DPAPI（Windows）。
 */
fun jvmDatabaseDirectory(appName: String = "brick", create: Boolean = true): String {
    val dir = File(System.getProperty("user.home"), ".$appName")
    if (create) dir.mkdirs()
    return dir.absolutePath
}
