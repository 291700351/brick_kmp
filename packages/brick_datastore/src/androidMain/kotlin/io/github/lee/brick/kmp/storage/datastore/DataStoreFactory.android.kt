package io.github.lee.brick.kmp.storage.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope

/**
 * Android：文件落在 `files/datastore/<fileName>`。
 *
 * **必须由 App 层单例持有**（`AppGraph` 里 `by lazy`），同一文件建第二个实例会抛异常。
 * 通常用 `context.applicationContext`，不要传 Activity（会泄漏）。
 */
fun createAndroidDataStore(
    context: Context,
    fileName: String = "settings.preferences_pb",
    scope: CoroutineScope,
): DataStore<Preferences> {
    val appContext = context.applicationContext
    return PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { appContext.preferencesDataStoreFile(fileName) },
    )
}
