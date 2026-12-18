package io.github.lee.brick.kmp.storage

import android.content.Context

/**
 * Android 实现：按文件名起一个 `SharedPreferences`，整个文件就是本 store 的命名空间。
 *
 * 读走内存缓存（`getString` 不碰磁盘），写用 `apply()` 异步落盘——
 * 同进程内 read-after-write 是一致的，不需要自己切 IO 线程。
 *
 * ```kotlin
 * val store = SharedPreferencesStore(context, "brick_cache")
 * ```
 */
class SharedPreferencesStore(
    context: Context,
    fileName: String = "brick_storage",
) : KeyValueStore {

    private val prefs =
        context.applicationContext.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    override suspend fun getString(key: String): String? = prefs.getString(key, null)

    override suspend fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override suspend fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override suspend fun clear() {
        prefs.edit().clear().apply()
    }
}
