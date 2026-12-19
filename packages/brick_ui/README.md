# brick_ui

状态到界面的映射层。**只做 `ResultStatus` 的四态渲染 + 三个容器，不做设计系统。**

颜色、字体、圆角、间距全部走 `MaterialTheme`，由 App 注入。一旦在这里封装
`BrickColors` / `BrickSpacing`，这个模块就会变成一个没人愿意引入的私有 UI 框架。

依赖刻意收窄：只依赖 `brick_foundation` + Compose，**不依赖 `brick_vm`**。
VM 层暴露的只是 `StateFlow<ResultStatus<T>>` 和 `Boolean`，组件收这两个类型就够，
没必要被绑死在某个基类上。

## 文件构成

| 文件                          | 内容                                     |
|-------------------------------|------------------------------------------|
| `ResultStatusContent.kt`      | 四态渲染（覆盖式）                       |
| `StatusBanner.kt`             | `Success.warning` 的顶部提示条           |
| `DefaultSlots.kt`             | 默认 loading / empty / failure 三种 slot |
| `RefreshableStatusContent.kt` | 四态 + 下拉刷新，接 VM 的 `refreshing`   |

## 核心决策：覆盖式，不是替换式

```kotlin
@Composable
fun <T> ResultStatusContent(
    status: ResultStatus<T>,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    loading: @Composable () -> Unit = { DefaultLoading() },
    empty: @Composable () -> Unit = { DefaultEmpty() },
    failure: @Composable (AppException) -> Unit = { DefaultFailure(it, onRetry) },
    content: @Composable (T) -> Unit,
)
```

数据一旦到位，`content` 子树就常驻，`Loading` / `Failure` 不会销毁它：

| 状态                     | 渲染                                            |
|--------------------------|-------------------------------------------------|
| `Success(data)`          | 只渲染 `content(data)`                          |
| `Success(data, warning)` | 渲染 `content(data)`，提示条交给 `StatusBanner` |
| `Loading` 且无数据       | 整屏 `loading()`                                |
| `Empty`                  | 整屏 `empty()`                                  |
| `Failure` 且无数据       | 整屏 `failure(error)`                           |

为什么不写成 `when` 替换式：`brick_repo` 的 `cacheThenRemote` 约定"远端失败不抹掉已展示数据"，
如果 UI 用 `when` 切分支，刷新失败会销毁 content 子树，滚动位置、输入框内容、展开的卡片全丢，
repo 层那套语义就白设计了。

**有数据时刷新失败不会走 `failure`**——那条路留给 `StatusBanner`，否则会在内容上盖一层错误页。

## 完整接线

```kotlin
@Composable
fun OrderScreen(vm: OrderViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()

    Column {
        StatusBanner(warning = state.warningOrNull, onDismiss = vm::dismissWarning)
        RefreshableStatusContent(
            status = state,
            refreshing = refreshing,
            onRefresh = vm::refresh,
        ) { orders -> OrderList(orders) }
    }
}
```

`collectAsStateWithLifecycle` 来自 `org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose`，
**不是** `androidx.lifecycle:*`（那个是 Android-only 坐标）。这部分依赖留给 App，
基础库不替业务决定生命周期策略。

## 为什么刷新进度是独立参数

```kotlin
RefreshableStatusContent(status, refreshing = vm.refreshing.collectAsStateWithLifecycle().value, onRefresh = vm::refresh)
```

`ResultStatus.Loading` 是 `data object`，拿它当刷新指示器会把 state 打成 Loading，
列表闪一下空白。`refreshing: Boolean` 只让小转圈转，内容不动。

## `AppException` 只出现在插槽上，不出现在 widget 上

分两类，别混：

| 位置 | 类型 | 理由 |
|---|---|---|
| `failure` 插槽 | `@Composable (AppException) -> Unit` | 这是页面最后一次能拿到 `code` 的地方，收窄成 `String` 不可逆 |
| `DefaultFailure` | `(message: String, onRetry)` | 渲染叶子，只负责把一句话画出来，不该认识错误码 |
| `StatusBanner` | `(message: String?)` | 同上，只画一条提示 |

插槽给富类型、widget 收窄，是为了两边都不亏：页面想要 `if (it.code == -403) 无权限插图` 时拿得到 `code`，
默认实现里一句 `DefaultFailure(it.msg, onRetry)` 就退回"只显示文案"。

**别用插槽做跳转。** 会话失效（`-401`）走 `EventChannel` 的一次性事件或网络层全局拦截，
在错误页里跳登录，每个页面都得抄同一段判断，而且会和"重试"按钮的操作互相打架。

`DefaultFailure` 收 `String` 还有一个实际好处：本地校验失败、空态兜底文案这些不是异常的场景能直接用，
不必为了满足签名去伪造一个 `AppException(code = 0, msg = ...)`。

## 默认 slot 的边界

- `DefaultLoading` / `DefaultEmpty` / `DefaultFailure` 都是**最简实现**，只为"能跑起来"
- 骨架屏、空态插画、401 的"重新登录"按钮，一律在调用处传自己的 slot
- `DefaultFailure` 只收**已成文的提示语**（`String`），空白才兜一句"加载失败"
- 基础库不猜业务：见到 `-401` 也不会自作主张显示"去登录"，更不会按 `code` 反推文案

## 踩坑记录

**`StatusBanner` 退出动画的文字会闪。** `AnimatedVisibility(visible = warning != null)` 在退出期间
`warning` 已经变 null，如果直接 `warning?.msg` 渲染，文字会先变成空串再收起高度。
实现里用 `lastShown` 兜住最后一次非空值。

**slot 默认值里不要写 `remember`。** 默认 lambda 每次重组都会新建，remember 在里面没有意义还漏内存。

**`@Stable` / `@Immutable` 别乱标。** 标错了编译器会跳过本该重组的地方，比不标更难查。

## 验证

```bash
./gradlew :brick_ui:compileKotlinJvm
```

`commonMain` 在 jvm / js / wasmJs 三个目标编译通过（Compose 编译器插件 + material3 1.13.0，
含 `PullToRefreshBox`）。这一层**没有单元测试**：Compose 的布局与测量在无显示环境下验不出来，
需要本机跑起来看。android / ios 目标同样需要本机编译。
