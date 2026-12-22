This is a Kotlin Multiplatform project targeting Android, iOS, Web, Desktop (JVM), Server.

## 基础库（packages/）

`packages/` 下是一套可独立复用的 KMP 基础库，按依赖方向分层，上层只依赖下层：

```
brick_vm         ViewModel 层：原生 androidx ViewModel 的薄封装
   ↑
brick_repo       Repository 层：safeCall / 重试 / SWR 缓存 / SingleFlight / 分页
   ↑
brick_network    网络层：Ktor + 响应信封 + 错误码收敛
   ↑
brick_foundation 基础设施：ApiResponse / AppException / ResultStatus / ExceptionMapper

brick_storage    存储层：KV 底座 + TTL JSON 缓存 + 内存 LRU（独立，不依赖 foundation）
                 给 brick_repo 的 cacheThenRemote 提供 fromCache / writeCache

brick_datastore  DataStore 封装：KeyValueStore 适配 + 类型化偏好 + Flow 监听（依赖 storage）

brick_secrets    密钥托管：Keystore / Keychain / 0600 文件，给 brick_db 的口令找地方放（独立）
brick_log        日志出口 + 脱敏：token / 口令进不了日志（零依赖）
brick_session    登录态：token 落 secrets、刷新单飞、登出清理顺序
brick_file       平台目录 + 原子写：files / cache / temp 三件套（kotlinx-io）
brick_config     运行时配置：baseUrl 归一化 + 环境推导日志阈值

brick_db         加密 SQLite（SQLCipher）：迁移 + 口令生成，android / jvm / ios（独立）

brick_ui         状态渲染层：ResultStatus 四态 + 提示条 + 下拉刷新（只依赖 foundation）
brick_image      图片加载：Coil 3 薄封装，图片与接口共用同一个 Ktor 引擎（独立）

brick_page       页面骨架：一次性事件 + 分页列表 + 一屏拼装（依赖 ui / vm / foundation）
```

**一句话规则：`ResultStatus<T>` 是唯一状态类型，页面直接消费 `StateFlow<ResultStatus<T>>`。**

| 模块               | 职责                                                        | 文档                                            |
|--------------------|-------------------------------------------------------------|-------------------------------------------------|
| `brick_foundation` | 响应信封、异常、状态、错误码                                | [README](./packages/brick_foundation/README.md) |
| `brick_network`    | 平台引擎（OkHttp / Darwin / Js）、客户端配置、`apiCall` / `apiOk` / `apiValue`、超时映射 | [README](./packages/brick_network/README.md)    |
| `brick_repo`       | Repository 基类、重试、SWR 缓存、并发合并、分页             | [README](./packages/brick_repo/README.md)       |
| `brick_vm`         | 原生 ViewModel 薄封装、单数据源页面基类                     | [README](./packages/brick_vm/README.md)         |
| `brick_storage`    | KV 底座、TTL JSON 缓存、LRU                                 | [README](./packages/brick_storage/README.md)    |
| `brick_ui`         | 四态渲染、warning 提示条、下拉刷新容器                      | [README](./packages/brick_ui/README.md)         |
| `brick_page`       | 一次性事件、触底分页、一屏拼装                              | [README](./packages/brick_page/README.md)       |
| `brick_datastore`  | DataStore 适配、类型化偏好、Flow 监听                       | [README](./packages/brick_datastore/README.md)  |
| `brick_secrets`    | 口令托管：Keystore / Keychain / 0600 文件                   | [README](./packages/brick_secrets/README.md)    |
| `brick_log`        | 日志出口 + 脱敏（token / 口令不进日志）                      | [README](./packages/brick_log/README.md)        |
| `brick_session`    | 登录态：token 落 secrets、刷新单飞、登出清理                  | [README](./packages/brick_session/README.md)    |
| `brick_file`       | 平台目录 + 原子写（files / cache / temp）                     | [README](./packages/brick_file/README.md)       |
| `brick_config`     | 运行时配置：baseUrl 归一化、环境 → 日志阈值                   | [README](./packages/brick_config/README.md)     |
| `brick_db`         | 加密 SQLite（SQLCipher）、版本化迁移、口令生成              | [README](./packages/brick_db/README.md)         |
| `brick_image`      | Coil 3 薄封装、磁盘/内存缓存、与接口共用 Ktor 引擎         | [README](./packages/brick_image/README.md)      |

错误码三段式（详见 foundation README）：

| 区间         | 来源                                                                 |
|--------------|----------------------------------------------------------------------|
| 正数         | 后端业务码                                                           |
| `-599..-100` | 传输层，值 = `-HTTP 状态码`（401 → `-401`）                          |
| `-1..-5`     | SDK 内部码：UNKNOWN / SERIALIZATION / NETWORK / TIMEOUT / EMPTY_BODY |

测试（共 212 个用例：packages 187 + `app/shared` 4 + `brick_db` 6 + `:server` 15）：

```bash
./gradlew :brick_foundation:jvmTest
./gradlew :brick_network:jvmTest
./gradlew :brick_log:jvmTest
./gradlew :brick_session:jvmTest
./gradlew :brick_file:jvmTest
./gradlew :brick_config:jvmTest
./gradlew :brick_repo:jvmTest
./gradlew :brick_vm:jvmTest
./gradlew :brick_storage:jvmTest
./gradlew :brick_secrets:jvmTest
./gradlew :brick_datastore:jvmTest
./gradlew :brick_page:jvmTest
./gradlew :brick_db:jvmTest          # 测试进程自动用 JDK 21（build 里已配 launcher）
./gradlew :server:test
```

`brick_ui` 与 `brick_image` 目前没有单元测试：前者是纯 Compose 渲染（要 instrumented / 截图测试才有意义），
后者依赖 Coil 的运行时行为，编译期验证不了——两者的验收都还在人工路径上。

### 5 分钟上手

发布到本地仓库，先确认能当依赖用：

```bash
./gradlew publishLocalRepo        # 产物在 build/maven-repo
```

消费端 `settings.gradle.kts`：

```kotlin
dependencyResolutionManagement {
    repositories {
        maven { url = uri("/path/to/BrickKMP/build/maven-repo") }
    }
}
```

坐标（**产物名是连字符，源码目录是下划线**，这是 KMP 发布约定，别写成 `brick_foundation`）：

```kotlin
implementation("io.github.lee.brick.kmp:brick-foundation:0.1.0")
implementation("io.github.lee.brick.kmp:brick-page:0.1.0")   // 会带出 ui / vm / foundation
implementation("io.github.lee.brick.kmp:brick-repo:0.1.0")
implementation("io.github.lee.brick.kmp:brick-network:0.1.0")
implementation("io.github.lee.brick.kmp:brick-storage:0.1.0")
```

最小一屏：

```kotlin
class OrderViewModel(private val repo: OrderRepo) : RefreshViewModel<List<Order>>() {
    init { load() }
    override suspend fun fetch(): ResultStatus<List<Order>> = repo.orders()
}

@Composable
fun OrderScreen(vm: OrderViewModel) {
    PageContent(vm) { orders -> OrderList(orders) }
}
```

列表页把 `PageContent` 换成 `PagingPage`、VM 换成 `PagingViewModel`，其余不用改。

### 发布

版本号只有一处：`gradle.properties` 的 `brick.version`。发布配置（坐标 / pom / sources / javadoc / 签名 / 仓库）全在
`build-logic/src/main/kotlin/brick.publishing.gradle.kts` 这一个约定插件里，库模块只要
`plugins { id("brick.publishing") }`，自己不用写任何发布代码。三条出口共用同一套产物，不会出现“本地能跑、Central 打回”。

**1. 本地验证（每次改库都该先跑）**

```bash
./gradlew publishLocalRepo          # 全部库模块 → build/maven-repo
./gradlew bundleCentralRepo         # 顺手检查东西齐不齐：build/distributions/brick-kmp-<version>.zip
```

产物里每个模块都有 `.pom` / `.jar` / `-sources.jar` / `-javadoc.jar` / `.module`，配了密钥还会多一圈 `.asc`。
`-javadoc.jar` 里只有 manifest 说明（API 文档以源码 KDoc 为准）——Central 只校验产物在不在，用 Dokka 换一份 HTML 不值得多装一整套插件。

**2. GitHub Packages（内部 / 私有依赖）**

```bash
export GITHUB_TOKEN=ghp_xxx        # 需要 write:packages
./gradlew publish -Pbrick.repo.github=true
```

**3. Maven Central（Portal bundle）**

```bash
# 签名密钥只从环境变量/属性来，绝不进仓库
export BRICK_SIGNING_KEY="$(gpg --armor --export-secret-keys <KEYID>)"
export BRICK_SIGNING_PASSWORD=<口令>        # 密钥有口令才设；无口令的密钥不设也行，插件会按空串处理

# Portal 的 User Token（central.sonatype.com → 账号 → Generate User Token），不是登录密码
CENTRAL_USERNAME=xxx CENTRAL_PASSWORD=yyy scripts/publish-central.sh
```

脚本做的事就三步：`bundleCentralRepo` → 检查版本不是 SNAPSHOT、签名密钥在 → `curl -F bundle=@... /api/v1/publisher/upload?publishingType=AUTO_RELEASE`。
`AUTO_RELEASE` 校验通过后自动发布，失败会返回具体是哪条要求没过。

第一次发布前还要在 Portal 认领 namespace `io.github.lee.brick.kmp`（按 `291700351` 这个 GitHub 用户名验证）。

**注意事项**

- `-Pbrick.version=0.1.1-SNAPSHOT` 只能发本地或私服，Central 不收 snapshot（插件会打一行提示）。
- 没配签名密钥时 `publish` 照常可用，只是没有 `.asc`；那时候别指望 Central 能过。
- 自建 Nexus / 公司私服：`-Pbrick.repo.url=... -Pbrick.repo.username=... -Pbrick.repo.password=...`。


### 兼容矩阵

| 项                        | 版本             |
|---------------------------|------------------|
| Kotlin                    | 2.5.0            |
| Gradle                    | 9.9.4（wrapper） |
| 构建 JDK                  | 17               |
| Ktor                      | 3.6.3            |
| kotlinx-coroutines        | 1.11.0           |
| kotlinx-serialization     | 1.13.0           |
| Compose Multiplatform     | 1.13.0           |
| JetBrains Lifecycle       | 2.11.0           |
| AGP / compileSdk / minSdk | 9.5.0 / 37 / 24  |

目标平台：`android`、`jvm`、`js(browser)`、`wasmJs(browser)`、`iosArm64`、`iosSimulatorArm64`。
`jvm` 一个目标同时覆盖 **macOS / Linux / Windows** 桌面（Compose Desktop 就是 JVM），
目录按各平台惯例落（`~/Library/Application Support` / `$XDG_DATA_HOME` / `%APPDATA%`，见 `brick_file`）。

**没有 `iosX64`**——`org.jetbrains.androidx.lifecycle` 的 iosX64 变体在 Maven 是 404，
Intel 模拟器用户用不了。

#### 模块 × 平台覆盖

16 个库模块（外加不进构建的 `_brick` 模板）全部声明了 `android` / `iosArm64` / `iosSimulatorArm64` / `jvm` / `wasmJs`，
唯一的例外是 `brick_db` 没有 `js`（理由见下一节）。`jvm` 一份代码同时是 macOS / Linux / Windows 桌面。

| 模块               | Android | iOS | 桌面 | Web (js) | Web (wasmJs) |
|--------------------|---------|-----|------|----------|--------------|
| `brick_boot`       | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_config`     | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_datastore`  | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_db`         | ✓       | ✓   | ✓    | —        | ✓            |
| `brick_file`       | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_foundation` | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_image`      | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_log`        | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_network`    | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_page`       | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_repo`       | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_secrets`    | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_session`    | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_storage`    | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_ui`         | ✓       | ✓   | ✓    | ✓        | ✓            |
| `brick_vm`         | ✓       | ✓   | ✓    | ✓        | ✓            |

验证口径：`./gradlew compileKotlinWasmJs` 在 Linux / CI 上覆盖全部 16 个模块 + `apps/*`；
`iosArm64` / `iosSimulatorArm64` 只能在 macOS 上编译（Kotlin/Native 的 Apple 目标需要 Xcode 工具链），
所以 iOS 那一列的 ✓ 表示"源码与依赖齐备"，实际编译必须在 mac 上跑一次。

### `brick_db` 的两条平台限制

都来自上游产物，不是本仓库的取舍：

- **没有 `js` 目标，只有 `wasmJs`**：`sqlx4k-sqlite` 只发 `wasm-js`，不发 `js`。
  **一旦某个模块依赖 `brick_db`，这个模块就必须删掉 `js { }` 目标**——`commonMain` 里对
  `brick_db` 的依赖在 `js` 变体上无解，`kotlinNpmInstall` 会报 `No matching variant`
  （`apps/baby` 就踩过这个坑）。新建 App 的模板默认 `js` + `wasmJs` 双开（不接 db 时两者都能跑），
  接 db 时把 `js` 删掉、只留 `wasmJs`。
- **浏览器里没有文件加密**：`sqlx4k-sqlite-cipher`（SQLCipher）不发 wasm，web 走官方
  `@sqlite.org/sqlite-wasm` + OPFS，库文件是明文、`passphrase` 被忽略。用 `brickDatabaseEncryption`
  查询能力，别在 UI 上假装"浏览器也加密"。
- **浏览器里没有文件加密**：`sqlx4k-sqlite-cipher`（SQLCipher）不发 wasm，web 走官方
  `@sqlite.org/sqlite-wasm` + OPFS，库文件是明文、`passphrase` 被忽略。用 `brickDatabaseEncryption`
  查询能力，别在 UI 上假装"浏览器也加密"。

### 依赖策略

**只有类型出现在公共签名里的依赖才是 `api`**，其余一律 `implementation`：

- `api`：Ktor `HttpClient`（`brickDefaults` 的参数、`apiCall` 的接收者）、`kotlinx.serialization.json`（`BrickJson` 暴露 `Json`）、Compose、`lifecycle-viewmodel`、`kotlinx-coroutines`
- `implementation`：`ktor-client-content-negotiation`、`ktor-serialization-kotlinx-json`（只在 `brickDefaults()` 内部 `install`）、`kotlinx-browser`（只有 `LocalStorageStore` 用）、`kotlinx-serialization-json`（`brick_secrets` 的 jvm 实现内部用它存 JSON，公共签名里只有 `String`）

要调版本就在 App 侧用 `resolutionStrategy` / constraint 覆盖，别来改库。

### 新增一个库模块

`packages/_brick` 是模板（下划线开头不会被 `settings.gradle.kts` include 进构建）：

```bash
cp -r packages/_brick packages/brick_foo
```

然后改三处：`build.gradle.kts` 的 namespace、源码目录里的包路径、README。
`plugins { id("brick.publishing") }` 模板里已经带好了——发布坐标、pom、仓库全在
`build-logic/src/main/kotlin/brick.publishing.gradle.kts`，模块自己不用再写任何发布配置。

### 新增一个 feature 模块

`features/_feature` 是模板（下划线开头不会被自动 include）：

```bash
cp -r features/_feature features/order
```

改三处：目录名、`build.gradle.kts` 的 `namespace`、源码包路径。`features/` 下的目录会被
`settings.gradle.kts` 的 `loadLocalAll("features")` 自动扫到并注册成 `:order`，不用手写 `include`。
详情见 [features/_feature/README.md](./features/_feature/README.md)。

feature 是应用层模块：只依赖 `packages/*` 和 `:core`，**彼此不互相依赖**，不发布 Maven（别加 `brick.publishing`）。
对外只导出两样东西：一个 `NavGraphBuilder` 扩展、一个 Koin `Module`（见下一节）。
app 那边两行接上：`modules(appModule, orderModule)` + `orderScreen(navigator = navigator)`。

跨 feature 跳转走「`core` 放契约，app 层实现导航」：

| 层 | 位置 | 内容 |
|---|---|---|
| 路由契约 | `core/.../navigation/AppRoutes.kt` | 路由字符串 + 参数 key 常量 |
| 导航能力 | `core/.../navigation/AppNavigator.kt` | 类型化接口，只有方法签名 |
| 实现 | `app/shared/.../navigation/NavControllerNavigator.kt` | 包着 `NavController`，栈参数在这决定 |
| 装配 | `app/shared/.../navigation/AppNavHost.kt` | 唯一的 NavHost，四宿主共用 |

页面只收 `() -> Unit` / `(T) -> Unit` 回调，既不 import 导航类型，也不 import 别人的 feature。

### 新建一个 App（一个仓库多个 app）

`apps/<名字>/` 下的每个目录是一个完整应用，依赖全部是**本地模块依赖**（`project(":brick_ui")`）：
改库代码立刻在这个 app 里生效，不需要 `publishToMavenLocal`、也不用升坐标。
为什么不做成独立仓库：`brick_*` 还在演进，独立仓库每次改动都要发版本才能验证，成本比收益高。

```bash
./scripts/new-app.sh notes io.github.lee.kmp.apps.notes   # 参数：目录名、包名（= applicationId）
./gradlew :apps:notes:desktopApp:run                      # 桌面最快看到效果
```

生成出来的结构（骨架在 `templates/app`，脚本负责改名 + 复制二进制资源）：

| 目录 | Gradle 模块 | 内容 |
|---|---|---|
| `core/` | `:apps:<名字>:core` | 路由字符串 + `AppNavigator` 接口，零 UI 依赖 |
| `features/hello/` | `:apps:<名字>:features:hello` | 一个空 feature：列表页 + 详情页 + Koin module |
| `shared/` | `:apps:<名字>:shared` | 组合根：主题 → Scaffold → NavHost，四宿主共用 |
| `androidApp/` | `:apps:<名字>:androidApp` | `Application` 起容器 + `setContent { App() }` |
| `desktopApp/` | `:apps:<名字>:desktopApp` | `main()` 起容器 + `Window { App() }` |
| `webApp/` | `:apps:<名字>:webApp` | js / wasmJs 共用一份 `main()` |
| `iosApp/` | — | Xcode 工程，框架 `Shared` 来自 `shared` 模块 |

`apps/` 不需要手改 `settings.gradle.kts`：`loadApps("apps")` 会扫目录自动 include
（`_` 开头跳过，规则同 `packages/`、`features/`）。

Android 启动图标、iOS 的 `.xcodeproj` 与 `xcassets` 是二进制，脚本从仓库现有的 `app/` 复制一份，
之后换成自己的就行。根目录的 `app/` 是仓库自带的示例 App（登录 + 分页 + 图片 + `:server` 联调），
新项目走 `apps/`，两者互不影响。

### 依赖注入：Koin

为什么是 Koin，而不是另外两个常见选项：

| 方案 | KMP 覆盖 | 代价 |
|---|---|---|
| **Koin 4.2.2** | android / jvm / ios / js / wasm 全端，纯运行时容器 | 构建期不校验依赖图，缺定义要到运行时报 `NoDefinitionFoundException`（用测试兜住，见下） |
| Hilt | ❌ Android 专属，KMP 公共代码里用不了 | — |
| kotlin-inject | KSP 编译期 DI，理念更硬 | 要引 KSP + 每个模块配 codegen，`wasmJs` / `js` 的 KSP 支持一直不稳；找一层抽象（Anvil 那套）在 KMP 上也不成熟 |

也就是说：**编译期校验很香，但它会把你锁在 JVM/Android 附近，而这个仓库的第一目标是五端一致**。

**坐标只在 `:core` 声明一处**（`api(libs.koin.core)` + `api(libs.koin.core.viewmodel)`），
所有 feature 都 `api(project(":core"))`，所以写 `module { }` / `single { }` / `get()` / `viewModelOf(::X)`
不需要每个模块再抄一遍版本号——版本漂移（4.1 与 4.2 混用）是这种多模块 KMP 仓库最容易踩的坑。
Compose 侧的两个坐标（`koin-compose` / `koin-compose-viewmodel`）由用到 UI 的模块自己声明。

**三个位置，各管一段：**

| 位置 | 内容 |
|---|---|
| `app/shared/.../di/AppModule.kt` | `appModule`：跨 feature、与宿主相关的东西（`AppConfig`、两个 `HttpClient`、`SecretStore`、`SecretSession`） |
| `features/<模块>/.../XxxDi.kt` | 每个 feature 自己的 `module { }`：Api / Repo / VM |
| `app/shared/.../di/KoinInit.kt` | `brickModules`：全 app 的模块清单，四个宿主 + `@Preview` 都只认这一处 |
| `app/shared/.../App.kt` | 只有 `AppRoot()`——Koin 4.2 起 Compose 默认就取全局容器，不需要再套 `KoinContext` |

**三种作用域，选错会出真 bug：**

- `single { }`：进程内唯一。`HttpClient` 必须 single——每次新建就是一个新的连接池 + 线程池；
- `factory { }`：每次 `get()` 新建，无状态或需要运行时参数时用；
- `viewModelOf(::Xxx)`：跟 `ViewModelStoreOwner` 同生命周期，页面里 `koinViewModel()` 取。

**容器在宿主入口启动，`App()` 只借容器：**

| 宿主 | 启动点 | 代码 |
|---|---|---|
| Android | `BrickApplication.onCreate()` | `startBrickKoin { androidContext(this@BrickApplication) }` |
| 桌面 | `main()`，第一次组合之前 | `startBrickKoin()` |
| Web（js / wasm） | `main()` | `startBrickKoin()` |
| iOS | `MainViewController()` | `startBrickKoin()`（幂等，Xcode 预览重复调用不炸） |

`App()` 里只有 `AppRoot()`，**不负责 start / close**（Koin 4.2 起 `KoinContext` 已废弃：
`LocalKoinScopeContext` 的默认值就是全局容器的 rootScope，宿主早就 `startBrickKoin()` 过了）。三个理由：

1. Android 的进程级时机是 `Application.onCreate`，放 `setContent` 里会随 Activity 重建反复 close/open，
   `single` 的 HttpClient（连接池 + 线程池）跟着一起废掉；
2. WorkManager / 推送 / ContentProvider 拿不到组合树，容器必须比 UI 活得久；
3. 预览和测试可以自己套一个容器，不用改 `App()`。

Android 侧的清单要登记：`<application android:name=".BrickApplication" ...>`。
`androidContext()` 把 `Context` 注册进容器，`brick_datastore` / `brick_db` 的
`createAndroidDataStore(context, ...)`、`androidDatabaseDirectory(context)` 以后直接 `get()`，不用一路传参。

**新增一个 feature 的装配 = 两行：**

```kotlin
// 1. features/order/.../OrderDi.kt
val orderModule = module {
    single { OrderApi(get(), baseUrl = MOCK_BASE_URL) }
    single { OrderRepository(get()) }
    viewModelOf(::OrderViewModel)
}

// 2. app/shared/.../di/KoinInit.kt 的 brickModules
val brickModules: List<Module> = listOf(appModule, authModule, demoModule, orderModule)
```

**依赖图要有测试兜住**（Koin 是运行时容器，写错了编译期不报）：

```kotlin
val koin = startKoin { modules(appModule, authModule, demoModule) }.koin
assertNotNull(koin.get<DemoRepository>())   // 整条链 HttpClient -> Api -> Repo 都会真的被创建
```

见 `app/shared/src/jvmTest/kotlin/.../DiGraphTest.kt`。真机上还可加 `koin-test` 的 `verify()`，
但它只支持 JVM，所以这里选了跨平台都能跑的"取一次"。

**R8 / release 注意：** Koin 的 `single { Foo(get()) }` 是 lambda，没有反射，正常不会被裁掉；
但如果用了 `koin-annotations`（KSP 注解扫描）或按名字取定义，release 必须补 keep 规则。
本仓库目前只用 DSL，不需要额外规则。

### 设计系统：`BrickTheme` 在 `packages/brick_ui`

颜色 / 字阶 / 圆角 / 间距在 `packages/brick_ui/src/commonMain/.../ui/theme/`，包名
`io.github.lee.brick.kmp.ui.theme`。**不要放回 `app/shared`**——feature 要取间距就得依赖 app，
那是一条反向依赖，编译期直接 `Unresolved reference 'theme'`。

App 最外层套一次 `BrickTheme { }`，页面里 `MaterialTheme.typography.*` + `BrickTheme.spacing.*`，
颜色一律走 `MaterialTheme.colorScheme.*`。

### JVM 目标：全仓 11，必须显式写

所有模块（`packages/*`、`core`、`features/*`、`app/shared`）的 **jvm 和 android 两个目标都钉 `JvmTarget.JVM_11`**，
`jvmToolchain(17)` 只决定用哪个 JDK 编译，**不会**替你设 jvmTarget——不写就是 17。

踩过的坑：`brick_network` 的 jvm 目标漏了这行（默认 17），`features/demo` 写了 11，
于是 `apiCall` 这种 `inline` 函数跨模块内联直接失败：

```
Cannot inline bytecode built with JVM target 17 into bytecode that is being built with JVM target 11.
```

规则：**新增模块时两个 jvmTarget 都要写**，模板 `packages/_brick` 和 `features/_feature` 里已经带好了。

**唯一例外：`:brick_db`。** 它依赖的 sqlx4k 是 Java 21 字节码（class 65）：

- **编译**不变，仍是 JVM 11；
- 它自己的**单元测试**在 `brick_db/build.gradle.kts` 里给 `Test` 任务指定了 JDK 21 的 launcher，
  `./gradlew :brick_db:jvmTest` 不用你手动换 JDK（Gradle 缺 21 时会按 foojay 规则自己拉一套）；
- **桌面端运行时**仍然需要 JDK 21（那是宿主的事，不归构建管）。

### 跑起来：`features/demo`

`features/demo` 是一个完整的参考实现，把整条链路串起来，五个平台都能直接跑：

```
HomeScreen（设计系统自检 + 会话面板 + 一个按钮）
   └─ AppRoutes.HOME
        ↓ nav.navigate(AppRoutes.DEMO)
DemoScreen（PagingViewModel + PagingPage 列表，点条目）
   └─ AppRoutes.DEMO
        ↓ navigator.openDemoDetail(id)
DemoDetailScreen（只证明 demoId 传过来了）
   └─ AppRoutes.DEMO_DETAIL = "feature/demo/detail/{demoId}"
```

装配只有四处：`di/KoinInit.kt` 的 `brickModules`、`AppRoot` 里 `demoGraph(navigator = navigator)`、
`features/demo/build.gradle.kts`、`app/shared` 里一句 `implementation(project(":demo"))`。
VM 不经过 app 的手：`DemoScreen` 的默认参数 `koinViewModel()` 直接从容器取，
依赖链 `DemoViewModel <- DemoRepository <- DemoApi <- HttpClient` 全在 Koin 里接好。

默认数据来自 `app/shared/.../di/DemoBackend.kt` + `MockClient.kt` 的 **MockEngine**，
所以不起 `:server` 也能跑、也不受模拟器网络影响。

地址只有一个来源：`appModule` 用 `DEMO_BASE_URL` 建出 `AppConfig`，
`features/demo` 的 `DemoApi` 也吃 `get<AppConfig>().baseUrl`——feature 里没有第二份常量，改一处全跟着走。

`:server` 现在也是**能用的真后端**（同一套信封、同一份封面编码器、真 401 触发刷新、真 CORS），
`./gradlew :server:run` 起来后，`AppModule.kt` 里改 `DEMO_BASE_URL`、把两个 `createMockClient(...)` 换成
`createHttpClient(...)` 就切过去了——路由表、状态机、切换步骤见 [server/README.md](./server/README.md)。

### 登录流程：`features/auth` + `brick_session`

`features/demo` 只证明"能取数"，登录这条链路是另外五个模块拼起来的：

```
启动 → SecretSession.restore()          读各平台 SecretStore（Keystore / Keychain / 0600 文件）
     → SessionState.Unknown             首帧转圈，不闪登录页
     → LoggedOut(reason) → LoginScreen  登录页（不在 NavHost 里），reason 决定要不要提示"已过期"
     → LoggedIn          → MainScaffold 主界面 + NavHost

登录 → AuthApi.login（**裸**客户端）→ AuthRepository 转 TokenPair → SecretSession.login() 落盘
请求 → BrickAuth 自动加 Authorization → 401 → SecretSession.refresh()（裸客户端）→ 重放一次
刷新 → Rotated 换 token 重放｜Unavailable 保留登录态等下次｜**Rejected 强制登出**
登出 → SessionState=LoggedOut(reason) → 删 secrets → onCleared() → 根页面换回登录页
```

六个刻意的决定：

1. **登录页不是一条路由**。登录态是"整棵树要不要存在"的开关：按 `SessionState` 分支渲染后，
   未登录时主界面没有任何实例，退出登录也不用 `popUpTo(0)` 清栈（清栈这活每加一个入口就得记一次）。
2. **两个 `HttpClient`**。登录 / 刷新必须走**不带** `BrickAuth` 的客户端（刷新请求自己 401 会再触发刷新，
   绕成死循环）；业务请求必须走**带** `BrickAuth` 的。合成一个必然牺牲其中一条，所以按 qualifier 分开：
   `AUTH_RAW_CLIENT` 那条是裸的。
3. **`Session` 和 `TokenProvider` 是同一个 `SecretSession` 实例**（`appModule` 里三条 `single` 指向它）。
   两条各自 `new` 一个，就会出现"UI 认为已登录、请求却没带 token"这种最难查的 bug。
4. **刷新失败分三态，只有"后端明确拒绝"才登出**。`refreshCall` 返回 `RefreshOutcome`：
   `Rotated` 换 token 重放；`Rejected` → `LoggedOut(EXPIRED)`，UI 自动回登录页并提示"登录已过期"；
   `Unavailable`（断网 / 超时 / 5xx）→ 登录态不动。
   演示里 `DemoBackend` 的 refresh 链只允许换 2 次，点「调用 /auth/me」到第 7~8 次就能看到自动登出；
   「模拟被踢」按钮演示业务侧主动 `session.expire(REVOKED)`。
5. **假后端有状态**（`DemoBackend`）。每个 access token 只给 2 次寿命，点第三次「调用 /auth/me」会 401 →
   刷新 → 重放；首页那一行结果和 Logcat 里的 `401 后已刷新并重放` 就是验收证据。
   固定 JSON 只能验证"能解出来"，验不了刷新有没有生效。
6. **假后端按字节读请求体，不挑容器类型**。`body as? TextContent` 只在
   "`setBody(对象)` + `ContentNegotiation`"这一条路径成立；手写 `setBody(byteArray)`、换序列化插件、
   或引擎把 body 包成 `ReadChannelContent` 时都会变成 400，还只说一句"请求体不是合法 JSON"。
   现在统一走 Ktor 的 `OutgoingContent.toByteArray()`，解不出来时把**具体原因**（偏移量、哪个字段）
   回给调用方，日志里则打脱敏后的原文。
   另一个真凶是 `app/shared` 漏装了序列化插件：`@Serializable` 能编过、`decodeFromString<T>` 能编过，
   但生成不出 `serializer()`，只有运行时才报 `Serializer for class 'MockLoginBody' is not found`，
   再被 `runCatching` 吞成一句"请求体不是合法 JSON"。插件已经补上。

Web 端没有 `SecretStore`（`brick_secrets` 明确不提供）：用 `InMemorySecretStore` 降级，
刷新页面登录态就没了——这是刻意的，浏览器里能持久化的地方都是明文。

* [/app/iosApp](./app/iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/app/shared](./app/shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./app/shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./app/shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./app/shared/src/jvmMain/kotlin)
    folder is the appropriate location.

* [/core](./core/src) is for the code that will be shared between all targets in the project.
  The most important subfolder is [commonMain](./core/src/commonMain/kotlin). If preferred, you
  can add code to the platform-specific folders here too.

* [/server](./server/src/main/kotlin) is for the Ktor server application
  (路由表与"怎么把 App 切过来"见 [server/README.md](./server/README.md)).

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :app:androidApp:assembleDebug`
- Desktop app:
  - Hot reload: `./gradlew :app:desktopApp:hotRun --auto`
  - Standard run: `./gradlew :app:desktopApp:run`
- Server: `./gradlew :server:run`
- Web app:
  - Wasm target (faster, modern browsers): `./gradlew :app:webApp:wasmJsBrowserDevelopmentRun`
  - JS target (slower, supports older browsers): `./gradlew :app:webApp:jsBrowserDevelopmentRun`
- iOS app: open the [/app/iosApp](./app/iosApp) directory in Xcode and run it from there.

For an app created under `apps/<名字>` (see 新建一个 App 一节), swap the `:app:` prefix for `:apps:<名字>:`,
e.g. `./gradlew :apps:notes:desktopApp:run` / `./gradlew :apps:notes:androidApp:installDebug`.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :app:shared:testAndroidHostTest`
- Desktop tests: `./gradlew :app:shared:jvmTest`
- Server tests: `./gradlew :server:test`
- Web tests:
  - Wasm target: `./gradlew :app:shared:wasmJsTest`
  - JS target: `./gradlew :app:shared:jsTest`
- iOS tests: `./gradlew :app:shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html),
[Compose Multiplatform](https://kotlinlang.org/compose-multiplatform/),
[Kotlin/Wasm](https://kotl.in/wasm/)…

We would appreciate your feedback on Compose/Web and Kotlin/Wasm in the public Slack channel [#compose-web](https://slack-chats.kotlinlang.org/c/compose-web).
If you face any issues, please report them on [YouTrack](https://youtrack.jetbrains.com/newIssue?project=CMP).
