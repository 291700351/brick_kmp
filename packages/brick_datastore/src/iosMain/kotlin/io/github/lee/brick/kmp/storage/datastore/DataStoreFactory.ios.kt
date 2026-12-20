package io.github.lee.brick.kmp.storage.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * iOS：默认写进 `Documents/`（会被 iCloud 备份）。
 *
 * 想改成 `Library/Application Support`（不备份、更符合"设置"语义）就从这里换目录，
 * 注意路径一旦变了，老用户的设置会读不到——要么迁移文件，要么接受重置。
 */
fun createIosDataStore(
    fileName: String = "settings.preferences_pb",
    scope: CoroutineScope,
): DataStore<Preferences> {
    val directory: String = run {
        val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
        requireNotNull(url) { "拿不到 iOS Documents 目录" }.path.orEmpty()
    }
    return PreferenceDataStoreFactory.createWithPath(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = { (directory + "/" + fileName).toPath() },
    )
}
