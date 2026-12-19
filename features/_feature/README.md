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
| `DemoNavigation.kt` | `NavGraphBuilder` 扩展，feature 的唯一出口 | 不导出 `Repository` / `Api` |

依赖方向是单向的：`features/* -> packages/*`，**feature 之间不要互相依赖**。
两个 feature 要共享东西（比如订单要被支付页引用），提到 `:core` 里去。

## 三个容易踩的坑

1. **不要加 `id("brick.publishing")`**：那是 `packages/` 的事，feature 不产出 Maven 产物。
2. **不要加 `iosX64()`**：`org.jetbrains.androidx.lifecycle` 没有 iosX64 变体，配置期就 404。
   桌面端 iOS 模拟器用 `iosSimulatorArm64()` 就够。
3. **`viewModel { }` 的 import 是 `androidx.lifecycle.viewmodel.compose.viewModel`，
   但依赖必须是 `org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose`**（multiplatform 版）。
   用 `androidx.lifecycle:` 那个 Android 专属坐标，js/wasm 目标会解析失败。

## 能单独运行吗

不能 —— KMP library 没有入口，是 app 把它装进去。想在浏览器/桌面上单独看这一屏，走 sandbox：
把 `DemoApi` 的 `HttpClient` 换成 `MockEngine`（`libs.ktor.client.mock`），复用真实 `DemoRepository` / `DemoViewModel`，
页面不用改。这一版没带 sandbox，需要时说一声。
