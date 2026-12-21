package io.github.lee.brick.kmp.file

import kotlinx.io.files.Path

/**
 * 桌面（JVM）目录：`~/.<appName>/{files,cache,temp}`。
 *
 * 放用户主目录而不是当前工作目录：从 IDEA 启动和从 Finder 双击启动，工作目录不一样，
 * 用相对路径会出现"换个方式启动就找不到数据库"的问题。
 */
fun jvmAppDirs(appName: String): AppDirs {
    require(appName.isNotBlank()) { "appName 不能为空" }
    val root = Path(System.getProperty("user.home"), ".$appName")
    return AppDirs(
        files = Path(root, "files"),
        cache = Path(root, "cache"),
        temp = Path(root, "temp"),
    ).ensureExists()
}
