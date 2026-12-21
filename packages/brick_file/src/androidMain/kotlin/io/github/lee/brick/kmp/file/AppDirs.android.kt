package io.github.lee.brick.kmp.file

import android.content.Context
import kotlinx.io.files.Path

/**
 * Android 目录：直接映射 `Context` 提供的三个位置，不做二次封装。
 *
 * - `filesDir` → `files`：内部存储、不备份到云、卸载才删，加密库和 token 只能放这里；
 * - `cacheDir` → `cache`：系统可随时清；
 * - `cacheDir/tmp` → `temp`：临时文件也放 cache 下，这样系统清缓存时不会漏。
 *
 * 传 `applicationContext`：传 Activity 会泄漏整个界面。
 */
fun androidAppDirs(context: Context): AppDirs {
    val app = context.applicationContext
    val cache = Path(app.cacheDir.absolutePath)
    return AppDirs(
        files = Path(app.filesDir.absolutePath),
        cache = cache,
        temp = Path(cache, "tmp"),
    ).ensureExists()
}
