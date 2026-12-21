# `features/_feature` 模块模板

应用层的一个业务 feature：**KMP 模块**（android / jvm / js / wasm / ios 全端），
上层拼网络、Repo、VM、页面，本身不发布到 Maven。

`_` 开头，所以不会被 `settings.gradle.kts` 自动 include —— 它只是个模板。

## 新建一个 feature

```bash
cd ~/Projects/AndroidProjects/BrickKMP
cp -r features/_feature features/order
```

改三处：

1. **目录名**：`features/order`（`settings.gradle.kts` 里的 `loadLocalAll("features")` 会自动扫到，注册成 `:order`）
2. **`build.gradle.kts`**：`android { namespace = "io.github.lee.kmp.apps.brick.order" }`
3. **源码包路径**：`src/commonMain/kotlin/io/github/lee/kmp/apps/brick/order/`，文件里 `package` 同步改

然后把 `DemoXxx` 全部改名成 `OrderXxx`，`DEMO_ROUTE` 改成 `order` 之类。
新的 `:order` 模块要挂进 app：`app/shared/build.gradle.kts` 里
`implementation(project(":order"))`，再在 `AppRoot` 的 `NavHost` 里加一行 `orderScreen(...)`。

## 目录里有什么

| 文件 | 职责 | 谁不该写在这里 |
|---|---|---|
| `DemoContract.kt` | `@Serializable` 的请求/响应 DTO | 别提到 `:core`，feature 私有 |
| `DemoApi.kt` | 拼 URL、传参、返回 `ApiResponse<T>` | 不判业务码、不 try/catch |
| `DemoRepository.kt` | 信封 → `ResultStatus` + `Page` | 不碰 Compose |
| `DemoViewModel.kt` | 游标、去重、`PagingViewModel` 子类 | 不持有 `HttpClient` 以外的平台对象 |
| `DemoScreen.kt` | 四态 + 分页 + 自己的 topBar | 不包全局 `Scaffold` |
| `DemoDi.kt` | 本 feature 的 Koin 模块：`Api` / `Repo` / `viewModelOf(::VM)` | 不往这里放别人的依赖，也不写 `HttpClient` |
| `DemoNavigation.kt` | `NavGraphBuilder` 扩展，feature 的唯一出口 | 不导出 `Repository` / `Api` |

依赖方向是单向的：`features/* -> packages/*`，**feature 之间不要互相依赖**。
两个 feature 要共享东西（比如订单要被支付页引用），提到 `:core` 里去。

## 跨 feature 跳转（本模板的 A 页要打开 B 页）

三层，各管一段，**feature 之间永远不互相依赖**：

| 层 | 放哪 | 内容 |
|---|---|---|
| 契约 | `:core` → `navigation/AppRoutes.kt` | 路由字符串 + 参数 key 常量 |
| 能力 | `:core` → `navigation/AppNavigator.kt` | 类型化方法（`back()`、`openOrderDetail(id)`…），只有接口 |
| 实现 | `app/shared` → `navigation/NavControllerNavigator.kt` | 包着 `NavController`，栈参数（`launchSingleTop`）写在这里 |

feature 只碰前两层：

```kotlin
// 1. core 里加一行路由 + 一个构造器
const val ARG_ORDER_ID = "orderId"
const val ORDER_DETAIL = "feature/order/detail/{$ARG_ORDER_ID}"
fun orderDetail(orderId: String) = "feature/order/detail/${orderId.encodeURLParameter()}"

// 2. core 的 AppNavigator 加一个方法
fun openOrderDetail(orderId: String)

// 3. 本 feature 的 Navigation 里把方法引用透给页面
DemoScreen(onBack = navigator::back, onOpenOrderDetail = navigator::openOrderDetail)
```

页面签名只收回调，**不 import 任何导航类型**，所以 `@Preview` 和 sandbox 都能跑。
模板里的 `DemoScreen` 现在只有 `onBack`，要跳别的 feature 时就加一个回调参数：

```kotlin
fun DemoScreen(
    vm: DemoViewModel = koinViewModel(),   // 默认从容器取，调用方不用管
    onBack: () -> Unit,
    onOpenOrderDetail: (String) -> Unit,   // 新增，由 DemoScreen 里的按钮调用
)
```

app 那边组装一次：

```kotlin
val nav = rememberNavController()
val navigator = remember(nav) { NavControllerNavigator(nav) }
AppNavHost(startDestination = AppRoutes.DEMO, navController = nav) {
    demoScreen(navigator = navigator)
    // orderScreen(navigator = navigator)
}
```

### 返回时带结果（B 选完回 A）

这个**不走 navigator**——结果是给特定那一页的，天然只有一处消费，在 A 自己的 route 上订阅：

```kotlin
// B：选完
nav.previousBackStackEntry?.savedStateHandle?.set("pickedId", id)
nav.popBackStack()

// A：composable(AppRoutes.DEMO) { entry -> } 里
LaunchedEffect(entry) {
    entry.savedStateHandle.getStateFlow<String?>("pickedId", null).collect { picked ->
        if (picked != null) {
            vm.onPicked(picked)
            entry.savedStateHandle["pickedId"] = null   // 必须清，否则进程重建会再消费一次
        }
    }
}
```

### 不要这样干

- `implementation(project(":order"))` 让 feature 之间直连：编译图变成网，改一个 DTO 全量重编，第一个双向依赖出现后就收不住了
- 把 `NavController` 传进 `DemoScreen`：页面只能在完整 app 里跑，preview 和 sandbox 全废
- 用 `SharedFlow<NavEvent>` 做页面按钮跳转：类型丢了、编译期不检查、栈操作不可控。事件总线只留给非 UI 层触发跳转（401 踢登录、推送唤起）

## 三个容易踩的坑

1. **不要加 `id("brick.publishing")`**：那是 `packages/` 的事，feature 不产出 Maven 产物。
2. **不要加 `iosX64()`**：`org.jetbrains.androidx.lifecycle` 没有 iosX64 变体，配置期就 404。
   桌面端 iOS 模拟器用 `iosSimulatorArm64()` 就够。
3. **VM 用 `koinViewModel()` 取，不要再用 `viewModel { createViewModel() }`**：
   后者要求调用方（app 层）先造好 VM，等于把 feature 的构造参数暴露出去；
   `koinViewModel()` 只认容器里的定义，feature 内部改构造函数，app 一行都不用动。
   （`koinViewModel` 来自 `koin-compose-viewmodel`，这里已声明；`koin-core` 由 `:core` 带过来。）

## 本 feature 的依赖图

`DemoDi.kt` 是这一屏的唯一装配点，app 只看见一个 `demoModule`：

```kotlin
val demoModule = module {
    single { DemoApi(get(), baseUrl = MOCK_BASE_URL) }   // get() 拿 appModule 的 HttpClient
    single { DemoRepository(get()) }
    viewModelOf(::DemoViewModel)                          // 页面里 koinViewModel() 取
}
```

复制模板后：

1. 文件改名 `OrderDi.kt`，`val orderModule = module { ... }`，类名同步换；
2. `app/shared/.../di/KoinInit.kt` 的 `brickModules` 里加一项：`listOf(appModule, demoModule, orderModule)`；
3. `app/shared/build.gradle.kts` 加 `implementation(project(":order"))`。

作用域约定：`HttpClient` 这类重对象一定 `single`（重复创建 = 多套连接池）；无状态工具用 `factory`；
ViewModel 一律 `viewModelOf(::Xxx)`，让生命周期跟着 `ViewModelStoreOwner` 走。

## 能单独运行吗

不能 —— KMP library 没有入口，是 app 把它装进去。想在浏览器/桌面上单独看这一屏，走 sandbox：
把 `DemoApi` 的 `HttpClient` 换成 `MockEngine`（`libs.ktor.client.mock`），复用真实 `DemoRepository` / `DemoViewModel`，
页面不用改。这一版没带 sandbox，需要时说一声。
