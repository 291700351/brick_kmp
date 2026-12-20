package io.github.lee.brick.kmp.storage.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import okio.Path.Companion.toPath
import java.io.File

/**
 * 桌面端：一个文件 = 一个 `DataStore`。
 *
 * **必须由 App 层 `by lazy` 持有**，每次调用都新建会撞"同一文件多个实例"的限制。
 *
 * @param directory 存放目录，通常是 `~/.<app>/`
 * @param scope DataStore 自己的协程作用域。用 App 级 `CoroutineScope(SupervisorJob() + Dispatchers.IO)`，
 *   不要传 `GlobalScope`（测试里停不掉）
 */
fun createJvmDataStore(
    directory: String,
    fileName: String = "settings.preferences_pb",
    scope: CoroutineScope,
): DataStore<Preferences> {
    val dir = File(directory).apply { mkdirs() }
    return PreferenceDataStoreFactory.createWithPath(
        // 文件坏了重建空偏好，而不是让 App 启动就崩（设置项丢了比重启崩好）
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { File(dir, fileName).absolutePath.toPath() },
    )
}
