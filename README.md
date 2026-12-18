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

brick_ui         状态渲染层：ResultStatus 四态 + 提示条 + 下拉刷新（只依赖 foundation）

brick_page       页面骨架：一次性事件 + 分页列表 + 一屏拼装（依赖 ui / vm / foundation）
```

**一句话规则：`ResultStatus<T>` 是唯一状态类型，页面直接消费 `StateFlow<ResultStatus<T>>`。**

| 模块               | 职责                                                        | 文档                                            |
|--------------------|-------------------------------------------------------------|-------------------------------------------------|
| `brick_foundation` | 响应信封、异常、状态、错误码                                | [README](./packages/brick_foundation/README.md) |
| `brick_network`    | Ktor 客户端配置、`apiCall` / `apiOk` / `apiValue`、超时映射 | [README](./packages/brick_network/README.md)    |
| `brick_repo`       | Repository 基类、重试、SWR 缓存、并发合并、分页             | [README](./packages/brick_repo/README.md)       |
| `brick_vm`         | 原生 ViewModel 薄封装、单数据源页面基类                     | [README](./packages/brick_vm/README.md)         |
| `brick_storage`    | KV 底座、TTL JSON 缓存、LRU                                 | [README](./packages/brick_storage/README.md)    |

错误码三段式（详见 foundation README）：

| 区间         | 来源                                                                 |
|--------------|----------------------------------------------------------------------|
| 正数         | 后端业务码                                                           |
| `-599..-100` | 传输层，值 = `-HTTP 状态码`（401 → `-401`）                          |
| `-1..-5`     | SDK 内部码：UNKNOWN / SERIALIZATION / NETWORK / TIMEOUT / EMPTY_BODY |

基础库测试：

```bash
./gradlew :brick_network:jvmTest
./gradlew :brick_repo:jvmTest
./gradlew :brick_vm:jvmTest
./gradlew :brick_storage:jvmTest
```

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

* [/server](./server/src/main/kotlin) is for the Ktor server application.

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
