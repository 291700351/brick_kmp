package io.github.lee.brick.kmp.storage.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 类型化偏好门面：比 [DataStoreStore]（只有 String）多出 `Int` / `Long` / `Boolean` / `Set<String>`
 * 和 `Flow` 监听——后两者才是 DataStore 相对 SharedPreferences 的真正增量。
 *
 * 每个读都要给默认值。**不做"可空读"**：`null` 会把"用户没设过"和"用户主动设成空"混成一个状态，
 * 设置页的开关很容易因此显示错。
 */
class BrickPreferences(
    private val store: DataStore<Preferences>,
) {

    fun observeString(key: String, default: String = ""): Flow<String> =
        store.data.map { it[stringPreferencesKey(key)] ?: default }

    fun observeInt(key: String, default: Int = 0): Flow<Int> =
        store.data.map { it[intPreferencesKey(key)] ?: default }

    fun observeLong(key: String, default: Long = 0L): Flow<Long> =
        store.data.map { it[longPreferencesKey(key)] ?: default }

    fun observeBoolean(key: String, default: Boolean = false): Flow<Boolean> =
        store.data.map { it[booleanPreferencesKey(key)] ?: default }

    fun observeStringSet(key: String, default: Set<String> = emptySet()): Flow<Set<String>> =
        store.data.map { it[stringSetPreferencesKey(key)] ?: default }

    suspend fun putString(key: String, value: String) {
        store.edit { it[stringPreferencesKey(key)] = value }
    }

    suspend fun putInt(key: String, value: Int) {
        store.edit { it[intPreferencesKey(key)] = value }
    }

    suspend fun putLong(key: String, value: Long) {
        store.edit { it[longPreferencesKey(key)] = value }
    }

    suspend fun putBoolean(key: String, value: Boolean) {
        store.edit { it[booleanPreferencesKey(key)] = value }
    }

    suspend fun putStringSet(key: String, value: Set<String>) {
        store.edit { it[stringSetPreferencesKey(key)] = value }
    }

    /** 删一个 key——五种类型都删一遍，调用方不用关心它当初是哪种类型存的。 */
    suspend fun remove(key: String) {
        store.edit {
            it.remove(stringPreferencesKey(key))
            it.remove(intPreferencesKey(key))
            it.remove(longPreferencesKey(key))
            it.remove(booleanPreferencesKey(key))
            it.remove(stringSetPreferencesKey(key))
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }
}
