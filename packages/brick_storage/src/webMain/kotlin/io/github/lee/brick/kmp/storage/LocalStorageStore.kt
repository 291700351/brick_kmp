package io.github.lee.brick.kmp.storage

import kotlinx.browser.localStorage

/**
 * Web 实现：浏览器 `localStorage`，js 和 wasmJs 共用这一份。
 *
 * 走 `org.jetbrains.kotlinx:kotlinx-browser`（`kotlinx.browser.localStorage`），
 * 不用给 js / wasmJs 各写一套 JS 互操作。
 * 注意别用 `kotlin-wrappers` 的 `kotlin-browser`：那个只提供 Web IDL 类型，
 * 没有 `localStorage` 访问器。
 *
 * 所有 key 自动加 [prefix] 前缀，[clear] 只删本 store 的 key——
 * `localStorage` 是整个域共享的，无脑 `clear()` 会把别的功能的数据一起清掉。
 *
 * 同步 API，容量几 MB；大对象请换 IndexedDB。
 */
class LocalStorageStore(private val prefix: String = "brick:") : KeyValueStore {

    override suspend fun getString(key: String): String? = localStorage.getItem(prefix + key)

    override suspend fun putString(key: String, value: String) {
        localStorage.setItem(prefix + key, value)
    }

    override suspend fun remove(key: String) {
        localStorage.removeItem(prefix + key)
    }

    override suspend fun clear() {
        val doomed = buildList {
            for (i in 0 until localStorage.length) {
                val k = localStorage.key(i)
                if (k != null && k.startsWith(prefix)) add(k)
            }
        }
        doomed.forEach { localStorage.removeItem(it) }
    }
}
