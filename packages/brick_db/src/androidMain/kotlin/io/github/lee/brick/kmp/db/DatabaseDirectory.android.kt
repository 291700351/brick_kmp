package io.github.lee.brick.kmp.db

import android.content.Context

/**
 * Android：放 `context.getDatabasePath()` 的父目录（`/data/data/<pkg>/databases`），
 * 这个目录默认就是应用私有的，其他 App 读不到。
 */
fun androidDatabaseDirectory(context: Context): String {
    val dbFile = context.applicationContext.getDatabasePath("__brick_probe__")
    val dir = requireNotNull(dbFile.parentFile) { "getDatabasePath 没有父目录" }
    dir.mkdirs()
    return dir.absolutePath
}
