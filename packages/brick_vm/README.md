# brick_vm

ViewModel 层。**不自研 ViewModel**，直接用 `androidx.lifecycle.ViewModel` 的 KMP 版本，
这一层只补两件事：异常兜底、`Flow → StateFlow` 的样板代码。

## 依赖坐标（最容易配错的一处）

KMP 里 `androidx.lifecycle:*` 是 **Android-only 坐标**，装到带 iOS/js 目标的模块会解析失败。
多平台必须用 JetBrains 那份，包名一样、Maven 坐标不同：

```toml
[versions]
jetbrains-lifecycle = "2.11.0"   # 和 androidx 的版本号不同步

[libraries]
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

| 成员                                | 说明                                       |
|-------------------------------------|--------------------------------------------|
| `state: StateFlow<ResultStatus<T>>` | 页面主状态                                 |
| `refreshing: StateFlow<Boolean>`    | 刷新进度，**独立于 state**                 |
| `load()`                            | 首屏：置 `Loading` 再取                    |
| `refresh()`                         | 下拉/重试：保留当前数据，只动 `refreshing` |
| `collectFrom(flow)`                 | 直接由 `cacheThenRemote` 这类 Flow 驱动    |
| `updateState {}`                    | 本地乐观更新（点赞、删除后即时改列表）     |

`refreshing` 为什么不能省：`ResultStatus.Loading` 是 `data object`，带不了 tip 和进度，
且刷新时把状态打回 `Loading` 会让列表**闪一下空白**。所以刷新期间 `state` 保持旧数据不动。

行为矩阵：

| 场景               | `state`                           | `refreshing`     |
|--------------------|-----------------------------------|------------------|
| 首屏 `load()`      | `Loading` → 结果                  | `false`          |
| 下拉 `refresh()`   | 保持旧数据                        | `true` → `false` |
| 刷新失败且已有数据 | `Success(旧数据, warning = 错误)` | `false`          |
| 刷新失败且无数据   | `Failure`                         | `false`          |

`load()` 和 `refresh()` 都会 `job?.cancel()`，连点两次不会发两个请求。

## StatusSource

界面组件（如 `brick_page` 的 `PageContent`）只依赖这个 4 成员接口，不依赖具体基类：

```kotlin
interface StatusSource<T> {
    val state: StateFlow<ResultStatus<T>>
    val refreshing: StateFlow<Boolean>
    fun refresh()
    fun dismissWarning() {}
}
```

`RefreshViewModel` 和 `PagingViewModel` 都实现了它。页面若直接用原生 `ViewModel`，
自己实现这三个成员（`dismissWarning` 有默认实现可不管）同样能被 `PageContent` 接住。

`dismissWarning()` 只清 `Success.warning`，数据和滚动位置都不动——顶部提示条关闭时用它，
不要重新 fetch。

## PagingViewModel

列表页基类：首载、下拉刷新、触底加载、去重、到底了。

状态分两根轴，**不要合成一个**：

| 轴   | 类型                               | 管什么                                 |
|------|------------------------------------|----------------------------------------|
| 首屏 | `StateFlow<ResultStatus<List<T>>>` | 有没有数据、首屏失败整屏错误页         |
| 底部 | `StateFlow<LoadMoreState>`         | 能不能再要一页、第二页失败只在底部提示 |

第二页失败**不动已加载的列表**。否则用户翻到第 5 页、第 6 页失败，整屏变错误页，得从头再翻。

```kotlin
class OrderViewModel(private val repo: OrderRepo) : PagingViewModel<Order>() {
    private var cursor: String? = null

    override suspend fun fetchFirst(): ResultStatus<List<Order>> {
        cursor = null                                   // 必须重置，否则刷新会接着老游标走
        return repo.page(cursor).also { cursor = it.cursorOrNull() }.mapData { it.items }
    }

    override suspend fun fetchNext(): ResultStatus<List<Order>> {
        val c = cursor ?: return ResultStatus.Empty      // 契约：没有下一页返回 Empty
        return repo.page(c).also { cursor = it.cursorOrNull() }.mapData { it.items }
    }

    override fun keyOf(item: Order): Any = item.id      // 开着去重
}
```

**契约：没有下一页时 `fetchNext()` 返回 `ResultStatus.Empty`**，不要返回 `Success(emptyList())`。
两者都能让列表停下，但 `Empty` 语义清楚，也不会在 UI 上闪一帧空态。

`loadMore()` 第一行是**同步**守卫：

```kotlin
if (_loadMore.value !is LoadMoreState.Idle) return
_loadMore.value = LoadMoreState.Loading
```

UI 的触底检测在一次滚动里会连发多次回调。守卫放进协程（异步切状态）等于没放——
中间那一段状态还是 `Idle`，照样打出多个请求。

`keyOf(item)` 返回稳定 id 就开启去重（同一 item 回来两次会让 `LazyColumn` 的 key 冲突直接崩）；
返回 null 表示不去重（时间线这类允许重复的场景）。整页都是重复数据时会自动置 `End`，不会无限请求。

## 平台注意事项

**JVM 桌面**：`viewModelScope` 走 `Dispatchers.Main`，桌面没有默认实现，会报
`Module with the Main dispatcher had failed to initialize`。
`app/desktopApp` 要依赖 `kotlinx-coroutines-swing`（catalog 里已有 `kotlinx-coroutinesSwing`）。

**单测**：用 `Dispatchers.setMain(testDispatcher)` 绕开，配合 `runTest(dispatcher)`：

```kotlin
private val dispatcher = StandardTestDispatcher()

@BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
@AfterTest fun tearDown() = Dispatchers.resetMain()

@Test fun x() = runTest(dispatcher) { advanceUntilIdle() }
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

17 个用例：

- `RefreshViewModelTest`（7）：首载 `Loading → Success`、刷新不闪屏、刷新失败保留数据挂 warning、
  空态刷新失败暴露 Failure、重复 `load` 只发一次请求、`collectFrom` 跟随 Flow、乐观更新
- `PagingViewModelTest`（10）：首载先 Loading、加载更多追加、加载中重复调用被丢弃、
  `Empty` 置 End、第二页失败保留列表、重复 key 过滤、整页重复停手、刷新失败挂 warning、
  刷新复位底部状态、`dismissWarning` 只清提示条
