package io.github.lee.brick.kmp.storage.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.lee.brick.kmp.storage.KeyValueStore
import kotlinx.coroutines.flow.first

/**
 * 把 DataStore 桥回 [KeyValueStore]：业务层不用区分这个 key 存在 SharedPreferences 还是 DataStore。
 *
 * 只映射字符串，因为 [KeyValueStore] 的契约就是字符串（对象编码归 `JsonCache`）。
 * 要 `Int` / `Boolean` / `Flow` 监听就用 [BrickPreferences]。
 *
 * **同一个文件全进程只能有一个 `DataStore` 实例**，[store] 必须由 App 层单例注入；
 * 在页面里新建会抛 `IllegalStateException: There are multiple DataStores active for the same file`。
 */
class DataStoreStore(
    private val store: DataStore<Preferences>,
) : KeyValueStore {

    override suspend fun getString(key: String): String? =
        store.data.first()[stringPreferencesKey(key)]

    override suspend fun putString(key: String, value: String) {
        store.edit { it[stringPreferencesKey(key)] = value }
    }

    override suspend fun remove(key: String) {
        store.edit { it.remove(stringPreferencesKey(key)) }
    }

    /** 只清本 DataStore 的文件，不影响同进程其他存储。 */
    override suspend fun clear() {
        store.edit { it.clear() }
    }
}
