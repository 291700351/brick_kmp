# brick_vm

ViewModel 层。**不自研 ViewModel**，直接用 `androidx.lifecycle.ViewModel` 的 KMP 版本，
这一层只补两件事：异常兜底、`Flow → StateFlow` 的样板代码。

## 依赖坐标（最容易配错的一处）

KMP 里 `androidx.lifecycle:*` 是 **Android-only 坐标**，装到带 iOS/js 目标的模块会解析失败。
多平台必须用 JetBrains 那份，包名一样、Maven 坐标不同：

```toml
jetbrains-lifecycle = "2.11.0"   # 和 androidx 的版本号不同步

jetbrains-lifecycle-viewmodel = { module = "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel", version.ref = "jetbrains-lifecycle" }
jetbrains-lifecycle-viewmodel-compose = { module = "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose", version.ref = "jetbrains-lifecycle" }
```

```kotlin
// build.gradle.kts
commonMain.dependencies {
    api(project(":brick_foundation"))
    api(libs.jetbrains.lifecycle.viewmodel)
    api(libs.kotlinx.coroutines.core)   // 必须自己声明，foundation 不导出 coroutines
}
```

`lifecycle-viewmodel-desktop` 会传递依赖 `androidx.lifecycle:lifecycle-viewmodel`，
这个只在 Google Maven，`settings.gradle.kts` 必须有 `google()`，否则报
`Could not find androidx.lifecycle:lifecycle-viewmodel:2.11.0`。

## 为什么不自研

自研 `BaseViewModel`（`CoroutineScope` + 手动 `close()`）要自己处理：
作用域取消时机、异常传播、`SavedStateHandle`、Compose 里的 `viewModel {}` 取用、
iOS 上不存在的 `ViewModelStoreOwner` 适配……全部由 androidx 现成的实现覆盖，没必要重造。

## BaseViewModel

```kotlin
abstract class BaseViewModel : ViewModel() {
    protected fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job
    protected open fun onUnhandled(e: Exception) {}
    protected fun <T> Flow<ResultStatus<T>>.asState(
        initial: ResultStatus<T> = ResultStatus.Loading,
        stopTimeoutMillis: Long = 5_000,
    ): StateFlow<ResultStatus<T>>
}
```

- `launchSafe`：Repo 层已经把业务/网络异常收敛成 `ResultStatus`，这一层兜的是编程错误
  （NPE、下标越界），默认吞掉并交给 `onUnhandled` 埋点，不让 App 崩。
- `asState`：`stateIn(viewModelScope, WhileSubscribed(5_000), Loading)`。
  选 `WhileSubscribed` 而不是 `Eagerly`：旋屏、切前后台不重新拉取。

  注意：**重新订阅会让 `cacheThenRemote` 重跑一遍**（缓存 → 远端），对 SWR 正好是"回来就刷新"。
  不想重新拉取就传 `Long.MAX_VALUE`。

## RefreshViewModel

单数据源页面的基类，子类只实现 `fetch()`：

```kotlin
class OrderListVm(private val repo: OrderRepo) : RefreshViewModel<List<Order>>() {
    override suspend fun fetch(): ResultStatus<List<Order>> = repo.list()
}
```

| 成员 | 说明 |
|---|---|
| `state: StateFlow<ResultStatus<T>>` | 页面主状态 |
| `refreshing: StateFlow<Boolean>` | 刷新进度，**独立于 state** |
| `load()` | 首屏：置 `Loading` 再取 |
| `refresh()` | 下拉/重试：保留当前数据，只动 `refreshing` |
| `collectFrom(flow)` | 直接由 `cacheThenRemote` 这类 Flow 驱动 |
| `updateState {}` | 本地乐观更新（点赞、删除后即时改列表） |

`refreshing` 为什么不能省：`ResultStatus.Loading` 是 `data object`，带不了 tip 和进度，
且刷新时把状态打回 `Loading` 会让列表**闪一下空白**。所以刷新期间 `state` 保持旧数据不动。

行为矩阵：

| 场景 | `state` | `refreshing` |
|---|---|---|
| 首屏 `load()` | `Loading` → 结果 | `false` |
| 下拉 `refresh()` | 保持旧数据 | `true` → `false` |
| 刷新失败且已有数据 | `Success(旧数据, warning = 错误)` | `false` |
| 刷新失败且无数据 | `Failure` | `false` |

`load()` 和 `refresh()` 都会 `job?.cancel()`，连点两次不会发两个请求。

## 平台注意事项

**JVM 桌面**：`viewModelScope` 走 `Dispatchers.Main`，桌面没有默认实现，会报
`Module with the Main dispatcher had failed to initialize`。
`app/desktopApp` 要依赖 `kotlinx-coroutines-swing`（catalog 里已有 `kotlinx-coroutinesSwing`）。

**单测**：用 `Dispatchers.setMain(testDispatcher)` 绕开，配合 `runTest(dispatcher)`：

```kotlin
private val dispatcher = StandardTestDispatcher()

@BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
@AfterTest fun tearDown() = Dispatchers.resetMain()

@Test fun x() = runTest(dispatcher) { ... advanceUntilIdle() ... }
```

**iOS / Web**：`Dispatchers.Main` 由 coroutines 自带实现，不需要额外依赖。

**iOS 目标只到 arm64**：JetBrains 的 lifecycle 只发布 `iosArm64` 和 `iosSimulatorArm64`，
**没有 `iosX64`**（`org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-iosx64` 在 Maven 上是 404）。
所以带 `brick_vm` 依赖的模块不能声明 `iosX64()`，否则报：

```
Couldn't resolve dependency 'org.jetbrains.androidx.lifecycle:lifecycle-viewmodel:2.11.0' in 'appleMain'
Unresolved platforms: [iosX64]
```

`packages/` 下四个模块和 `app/shared` 统一只声明 `iosArm64()` + `iosSimulatorArm64()`。
Apple Silicon 上用 `iosSimulatorArm64` 跑模拟器，Intel 模拟器已无支持。

## 测试

```bash
./gradlew :brick_vm:jvmTest
```

7 个用例：首载 `Loading → Success`、刷新不闪屏、刷新失败保留数据挂 warning、
空态刷新失败暴露 Failure、重复 `load` 只发一次请求、`collectFrom` 跟随 Flow、乐观更新。
