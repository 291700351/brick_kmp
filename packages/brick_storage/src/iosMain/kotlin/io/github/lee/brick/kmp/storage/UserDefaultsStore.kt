package io.github.lee.brick.kmp.storage

import platform.Foundation.NSUserDefaults

/**
 * iOS 实现：`NSUserDefaults`，可用 `suiteName` 隔出独立域（App Group 共享也能用）。
 *
 * 注意 NSUserDefaults 由系统异步落盘，进程被强杀时最后几次写入可能丢——
 * 缓存数据可以接受，关键数据请用文件或数据库。
 */
class UserDefaultsStore(suiteName: String? = null) : KeyValueStore {

    private val defaults: NSUserDefaults =
        if (suiteName == null) NSUserDefaults.standardUserDefaults
        else NSUserDefaults(suiteName = suiteName)

    override suspend fun getString(key: String): String? = defaults.stringForKey(key)

    override suspend fun putString(key: String, value: String) {
        defaults.setObject(value, key)
    }

    override suspend fun remove(key: String) {
        defaults.removeObjectForKey(key)
    }

    override suspend fun clear() {
        defaults.dictionaryRepresentation().keys
            .filterIsInstance<String>()
            .forEach { defaults.removeObjectForKey(it) }
    }
}
