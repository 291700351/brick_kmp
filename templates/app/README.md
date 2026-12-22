# __APP_NAME__

`__APP_NAME__` 是 BrickKMP 聚合工程里的一个 app，由 `scripts/new-app.sh` 生成。

## 结构

```
apps/__APP_NAME__/
├── core/          # 应用契约：路由字符串 + AppNavigator 接口（零 UI 依赖）
├── features/hello # 示例 feature，换成你的第一个业务页面
├── shared/        # 组合根：主题 + 全局 Scaffold + NavHost + Koin 装配
├── androidApp/    # Android 宿主（Application 里起容器）
├── desktopApp/    # 桌面宿主（JVM，Compose Desktop）
├── webApp/        # Web 宿主（js / wasmJs 共用一份 main）
└── iosApp/        # iOS 宿主（Xcode 工程，框架 Shared 来自 shared 模块）
```

四个宿主都只做一件事：**在第一次组合之前把容器起起来，然后调 `App()`**。
业务代码一行都不在宿主里，加页面也不会去动它们。

## 跑起来

```bash
# 桌面（最快看到效果，不用模拟器）
./gradlew :apps:__APP_NAME__:desktopApp:run

# Web：跑完打开 build/dist/wasmJs/productionExecutable/index.html
./gradlew :apps:__APP_NAME__:webApp:wasmJsBrowserDevelopmentRun

# Android：需要本机 Android SDK，装到设备/模拟器
./gradlew :apps:__APP_NAME__:androidApp:installDebug

# iOS：用 Xcode 打开 apps/__APP_NAME__/iosApp/iosApp.xcodeproj
```

## 加一个 feature

1. 复制 `features/hello` → `features/<你的feature>`（目录名就是 Gradle 模块名，自动被 include）；
2. 改 `build.gradle.kts` 里的 `namespace`、`src/` 下的包路径；
3. 在 `core/AppRoutes.kt` 加路由常量，在 `core/AppNavigator.kt` 加一个类型化方法；
4. `shared/navigation/NavControllerNavigator.kt` 实现那个方法（栈控制参数全写在这里）；
5. `shared/di/KoinInit.kt` 的 `brickModules` 里加上新 feature 的 module；
6. `shared/App.kt` 的 `NavHost` 里挂 `xxxGraph(navigator)`。

## 初始化（DI / Http / 日志）

这三样全在 `brick_boot` 里，app 侧只有 `shared/di/KoinInit.kt` 的三个东西：

```kotlin
private const val BASE_URL = "https://api.example.com"

val appModule: Module = module { /* app 级单例 */ }
val brickModules: List<Module> = listOf(appModule, helloModule)

fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin =
    brickStart(baseUrl = BASE_URL, modules = brickModules, declaration = declaration)
```

宿主入口照旧调 `startBrickKoin()`（Android 在 `AppApplication.onCreate`，其余在 `main` /
`MainViewController`），幂等。启动后容器里就有：

| 类型 | 来源 | 说明 |
|---|---|---|
| `BuildInfo` | 平台探测 | Android 读 `PackageManager`，iOS 读 `Info.plist` |
| `AppConfig` | `brick_config` | `baseUrl` 归一化 + 日志阈值；拼路径用 `config.url(...)` |
| `HttpClient` | `brick_network` | 单例，超时/重试/JSON/日志已配好，带 `tokenProvider` 后自动带 token |

日志不用初始化：`brickStart` 已 `BrickLog.install(platformLogger(), config.logLevel)`，
直接 `BrickLog.d(TAG, "...")`。接一个 feature 时只加一行 `xxxModule` 到 `brickModules`。

## 依赖

所有 `brick_*` 都是**本地模块依赖**（`project(":brick_ui")`），改库代码立刻在本 app 生效，
不需要 `publishToMavenLocal`。这也是新 app 建在本仓库里、而不是独立仓库的原因。
