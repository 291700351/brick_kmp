package io.github.lee.brick.kmp.db

import io.github.lee.brick.kmp.file.jvmAppDirs
import java.io.File

/**
 * 桌面（macOS / Linux / Windows）的库目录 = `jvmAppDirs(appName).files`。
 *
 * 以前是 `~/.<appName>`，和 `brick_file` 的目录各写一套；现在统一到 `AppDirs.files`：
 * 库是"用户数据"，放 cache 目录会被系统清掉，这属于真实事故而不是洁癖。
 *
 * **老数据兼容**：`~/.<appName>` 里如果已经有 `*.db`，继续用老目录，绝不因为升级而
 * "库不见了"。想迁到新位置就手动 `mv`，之后这个分支自然不再命中。
 *
 * 桌面端**没有 OS 级密钥库**：口令只能靠"文件权限 + 操作系统账户隔离"保护。
 * 想在桌面做真隔离，得自己接 Keychain（macOS）/ DPAPI（Windows）/ libsecret（Linux）。
 */
fun jvmDatabaseDirectory(appName: String = "brick", create: Boolean = true): String {
    val legacy = File(System.getProperty("user.home"), ".$appName")
    if (legacy.isDirectory && legacy.listFiles()?.any { it.isFile && it.name.endsWith(".db") } == true) {
        return legacy.absolutePath
    }
    return jvmAppDirs(appName, create).files.toString()
}
