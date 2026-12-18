package io.github.lee.brick.kmp.storage

/**
 * 跨平台 KV 底座：只接受字符串，对象编码交给上层（见 [JsonCache]）。
 *
 * 为什么是 `suspend`：现在四个平台的实现其实都是同步的（SharedPreferences /
 * NSUserDefaults / localStorage / 文件），但将来换成 DataStore、SQLDelight 甚至 MMKV
 * 时一定是异步的。接口先定成 `suspend`，换实现时业务代码不用改。
 *
 * 各平台实现由 App 自己构造（都要传平台相关参数，没法在 common 里 `expect` 出一个统一工厂）：
 *
 * | 平台 | 实现 | 构造参数 |
 * |---|---|---|
 * | Android | `SharedPreferencesStore` | `Context` + 文件名 |
 * | JVM | `FileStore` | 目录 |
 * | iOS | `UserDefaultsStore` | `suiteName`（可选） |
 * | Web | `LocalStorageStore` | key 前缀 |
 */
interface KeyValueStore {

    /** 不存在或已失效返回 null。 */
    suspend fun getString(key: String): String?

    suspend fun putString(key: String, value: String)

    suspend fun remove(key: String)

    /** 清空**本 store 的命名空间**，不影响同进程的其他数据。 */
    suspend fun clear()
}

/** 是否存在（值为空字符串也算存在）。 */
suspend fun KeyValueStore.contains(key: String): Boolean = getString(key) != null
