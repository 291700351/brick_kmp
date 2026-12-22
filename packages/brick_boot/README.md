# brick_boot

启动装配的全部内容，App 侧一行：**平台构建信息 → `AppConfig` → `HttpClient` → 日志安装**。

**它解决的是"每个 App 的 `KoinInit` 一字不差抄一遍，改一次要改 N 个 App"**：这三样和业务零关系，
却每个 App 都必须有、而且必须一致（尤其 HttpClient 必须是单例，否则每个调用点一个新连接池）。

## 文件构成

| 文件                                  | 内容                                                        |
|---------------------------------------|-------------------------------------------------------------|
| `BrickBoot.kt`                        | `brickBootModules(baseUrl, buildInfo)`、`brickStart(...)`    |
| `PlatformBuildInfo.kt`                | `expect fun platformBuildInfo(): BuildInfo`                 |
| `PlatformBuildInfo.{android,jvm,ios,web}.kt` | 四个平台 actual：版本号 / 是否是 Debug 包            |

`webMain` 一份 actual 同时服务 `js` 和 `wasmJs`——两个 Web 目标行为完全一致，分开写只会改一处漏一处。

## 用法

App 侧只有这一行（`apps/*/shared` 的 `startBrickKoin`）：

```kotlin
private const val BASE_URL = "https://api.example.com"

fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin =
    brickStart(baseUrl = BASE_URL, modules = brickModules, declaration = declaration)
```

调用点是**各宿主入口**，因为容器必须比 UI 活得久：

| 平台    | 调用点                                                              |
|---------|---------------------------------------------------------------------|
| Android | `Application.onCreate()`，`declaration` 里 `androidContext(this)`    |
| iOS     | `MainViewController()`（或 `AppDelegate`），早于第一次组合          |
| 桌面    | `main()`，早于 `application { }`                                    |
| Web     | `main()` 首行，早于 `CanvasBasedWindow` / `ComposeViewport`          |

放进 `setContent` 会随 Activity 重建反复 start/close，单例 HttpClient 的连接池跟着重开。

## 装配了什么，没装配什么

装配：`BuildInfo`、`AppConfig`、`HttpClient`（`single`）、一次 `BrickLog.install`（阈值取自 `AppConfig.logLevel`）。

**没装配**：db（要 App 决定 `fileName` 和迁移）、storage / datastore（要 App 决定命名空间）、
navigation、主题。这些每个 App 形态不同，库替它猜只会猜错——`brick_db` 的装配见该包 README。

## 四个刻意的决定

- **返回 `List<Module>` 而不是自己 `startKoin`**：容器启动时机归宿主（Android 的 `Application`、
  其余平台的 `main`），库里只说"该装什么"。这也让 `brickBootModules(...)` 能在 `@Preview` 里单独用。
- **库的 module 在前、App 的在后**：Koin 后定义覆盖先定义。App 想换 HttpClient（加拦截器、换引擎）
  或换 AppConfig，在自己的 module 里重定义一次即可，不用改库。
- **幂等**：已启动就直接返回同一个容器。Xcode 预览、Compose 预览会重复调入口，重复 `startKoin`
  会抛 `KoinAppAlreadyStartedException`。
- **日志只在这一处装**：阈值来自 `AppConfig.logLevel`（DEBUG / INFO / WARN 由环境推导）。
  分散到四个宿主，迟早有一个漏了，线上就把 URL 和 body 打进日志。

## 平台差异（重要）

| 平台         | versionName / versionCode                              | `isDebug`     |
|--------------|--------------------------------------------------------|---------------|
| Android      | `PackageManager`（安装包本身）                          | `FLAG_DEBUGGABLE` |
| iOS          | `Info.plist` 的 `CFBundleShortVersionString` / `CFBundleVersion` | **恒 `true`** |
| 桌面（JVM）  | 固定 `0.1.0` / `1`                                     | **恒 `true`** |
| Web（js/wasmJs）| 固定 `0.1.0` / `1`                                  | **恒 `true`** |

只有 Android 能真正探测包型。`isDebug` 恒 `true` 意味着**环境是 `DEBUG`、日志阈值是 `DEBUG`**：
桌面 / iOS / Web 打正式包时，必须由构建脚本显式传

```kotlin
brickStart(
    baseUrl = BASE_URL,
    modules = brickModules,
    buildInfo = BuildInfo(versionName = "1.2.0", versionCode = 12, isDebug = false),
)
```

不去猜的理由见各 actual 的注释：jar 名里没有版本号语义；Kotlin/Native 的 `Platform.isDebugBinary`
是 opt-in 实验 API，库不该为一个布尔值锁实验符号。

## 依赖

`api`：`brick_config`（`BuildInfo` / `AppConfig` 在公共签名里）、`brick_network`（对外给的就是
`HttpClient`）、`koin-core`（`Module` / `Koin` / `KoinAppDeclaration` 在公共签名里）。
写 `implementation` 会让消费者编译不过。

## 测试

`jvmTest` 覆盖四件事：三个 `single` 都装配成功、`baseUrl` 归一化、重复启动返回同一容器、
App 的 module 能覆盖库的定义。平台探测本身（`platformBuildInfo`）依赖宿主环境，不做单测。
