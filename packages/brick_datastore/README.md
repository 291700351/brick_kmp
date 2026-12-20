# brick_datastore

DataStore 的封装：**一个 `KeyValueStore` 实现 + 一个类型化偏好门面**，不重写存储。

为什么在已经有一整套 KV 实现（SharedPreferences / NSUserDefaults / localStorage / 文件）之后还要它：

| 能力 | `brick_storage` 的 KV 实现 | DataStore |
|---|---|---|
| 读单个 key | ✅ | ✅ |
| 类型化（Int / Boolean / Set） | ❌ 全是 String | ✅ `BrickPreferences` |
| 变更监听 | ❌ | ✅ `Flow<Preferences>` |
| 事务性写入 / 原子写 | ❌ 各自为政 | ✅ 官方保证 |
| 额外依赖 | 0 | datastore-core + okio |

结论：**普通缓存和 token 用 `brick_storage`，设置页那种"改了要自动刷新 UI"的场景用 DataStore。**
两者共存没问题，`DataStoreStore` 实现了同一个 `KeyValueStore` 接口，业务代码不用区分。

## 用法

```kotlin
// 1. 建实例：一个文件全进程只能有一个，放 AppGraph 里 by lazy
val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
val dataStore = when (platform) {
    android -> createAndroidDataStore(context, "settings.preferences_pb", scope)
    ios     -> createIosDataStore("settings.preferences_pb", scope)
    desktop -> createJvmDataStore(jvmDataDir, "settings.preferences_pb", scope)
}

// 2. 当 KeyValueStore 用（和 SharedPreferences 实现完全等价）
val kv: KeyValueStore = DataStoreStore(dataStore)

// 3. 或当类型化偏好用
val prefs = BrickPreferences(dataStore)
prefs.putBoolean("dark", true)
val dark by prefs.observeBoolean("dark").collectAsState()   // 改了自动重组
```

## 平台工厂

| 平台 | 函数 | 文件落在 |
|---|---|---|
| Android | `createAndroidDataStore(context, fileName, scope)` | `files/datastore/<fileName>` |
| iOS | `createIosDataStore(fileName, scope)` | `Documents/<fileName>` |
| JVM | `createJvmDataStore(directory, fileName, scope)` | `<directory>/<fileName>` |
| Web | 未封装 | 浏览器没有文件系统；`DataStoreStore` 接受任何 `DataStore<Preferences>`，要用就自己用官方的 `WebLocalStorage` 建一个传进来 |

三个工厂都装 `ReplaceFileCorruptionHandler`：**文件坏了重建空偏好，而不是让 App 启动就崩**。
设置项丢了可以重设，启动崩溃是致命的。

## 三个坑

**1. 同一文件只能有一个实例。** 在页面里 `createXxxDataStore(...)` 会抛
`IllegalStateException: There are multiple DataStores active for the same file`。必须在 `AppGraph` 做单例。

**2. 只支持 Preferences。** KMP 里没有 proto DataStore，也没有自定义 Serializer 的 TypedDataStore。
要存复杂对象：`JsonCache`（brick_storage）继续用，或者自己编码成 String 塞进偏好。

**3. 不适合大量数据。** Preferences DataStore 每次写入**整文件重写**，当 KV 缓存用、key 一多就慢。
大块缓存走 `FileStore`。

## 验证

```bash
./gradlew :brick_datastore:jvmTest
```

4 个用例：`KeyValueStore` 语义（含覆盖写、删、清空）、类型化偏好默认值、`Flow` 收到后续修改、文件确实落盘。
`commonMain` 在 jvm / js / wasmJs 编译通过；android / ios 目标需要本机编译。
