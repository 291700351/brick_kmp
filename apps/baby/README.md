# baby — 宝宝成长记录（家庭协作）

一个**不带广告、数据本地加密、能导出给医生**的育儿记录 App。技术验证的是 BrickKMP 最硬的那条链路：
加密 SQLite（`brick_db`）+ 本地优先同步 + 一码三端（手机记录 / 桌面出报告）。

v1 只做**一件事做到能用**：三键记录喂养 / 睡眠 / 尿布，并回答"上次喂奶多久前"。

## 跑起来

```bash
./gradlew :apps:baby:desktopApp:run          # 桌面
./gradlew :apps:baby:androidApp:installDebug # Android
open apps/baby/iosApp/iosApp.xcodeproj       # iOS（Xcode 里跑，framework 由 Gradle 构建）
```

测试要 JDK 21（`brick_db` 的 JVM 产物是 Java 21 字节码，编译目标仍是 JVM 11）：

```bash
./gradlew :apps:baby:features:track:jvmTest
```

## 结构

```
apps/baby
├── core                 路由契约：AppRoutes（路由字符串）+ AppNavigator（语义化跳转接口）
├── features/track       唯一的功能模块：记录 + 摘要 + 同步
│   ├── model            BabyEvent / Timeline（纯函数，可单测）
│   ├── data             TrackSchema / EventDao / SyncCodec / TrackRepository / BabyDatabase
│   └── ui               TimelineViewModel（状态）+ TimelineScreen（纯 UI）
├── shared               组合根：BrickTheme + NavHost + Koin 装配 + 各平台 SecretStore
├── androidApp           宿主：Application 里 startBrickKoin()
├── desktopApp           宿主：main() 里 startBrickKoin()
└── iosApp               宿主：MainViewController() 里 startBrickKoin()
```

接一个新 feature = 三步：`features/xxx` 里写 `xxxModule` + `xxxGraph`，然后在 `shared` 的
`brickModules` 加一项、`App.kt` 里加一行 `xxxGraph(...)`。

## 初始化（DI / 日志）

只有一处：`shared/di/KoinInit.kt`。

```kotlin
fun startBrickKoin(declaration: KoinAppDeclaration = {}): Koin   // 三个宿主各调一次，幂等
val brickModules: List<Module> = listOf(appModule, trackModule)  // 接 feature 就在这里加
```

`App()` 只借用已有容器，自己**不** startKoin——否则旋转屏幕会重复启动。日志在 `startBrickKoin`
里装一次（`BrickLog.install(platformLogger(), LogLevel.DEBUG)`），不散落在三个宿主里。

## 几个必须写下来的取舍

**1. 为什么摘要窗口是"过去 24 小时"，不是自然日。**
算自然日要时区、夏令时、`00:00` 边界，手里没有 `kotlinx-datetime` 时自己手写只会写错。
24 小时滑动窗口对"上次喂奶多久前"这个问题是等价的，且不需要任何时区知识。
接上日期库之后再换，`TodaySummary` 结构不用动。

**2. 为什么没有 Web 端。**
`brick_db` 基于 SQLCipher，只有 android / jvm / ios 三个产物（浏览器 wasm 里没有等价物）。
硬上 web 等于"抽掉加密库、写第二套实现"，那就不是同一份代码了。
记录类 App 的主场景是手机 + 桌面出报告，这也正是 KMP 的护城河。

**3. 为什么没有 `current_sleep` 这样的状态表。**
"正在睡"完全可以从"`kind=sleep` 且 `ended_at is null`"推导出来。多一张状态表就多一个
"两张表不一致"的 bug 源，而它在这个数据量下的性能收益是 0。

**4. 为什么删除用墓碑而不是真删。**
家庭协作里 A 删掉的记录，B 的设备不知情就会在下次同步时把它"复活"。所以删除写成
`deleted=1` + 更新 `updated_at`，让删除本身成为一条可同步的事实。真删等接入服务端后按保留期清理。

**5. 同步 v1 为什么只是"导出/导入一个 JSON"。**
跨设备同步的最小可用形态就是"把一台机器的数据搬到另一台"。`SyncCodec.encode/decode` +
`merge`（按 `updated_at` 做 last-write-wins，同毫秒保留本地以避免无意义刷写）已经覆盖
"爸妈两台手机各自记、偶尔对一次"的真实场景。真正的增量同步（服务端 + 向量时钟）属于 v2，
先别在没有用户的地方造服务端。

**6. 库口令为什么走 `SecretStore` 而不是 DataStore。**
`brick_secrets`：Android 用 Keystore 里的 AES 密钥加密、iOS 用 Keychain、桌面是 0600 文件。
把钥匙和库放同一个目录，加密就只是自我安慰——**桌面这一档的保护边界确实只有文件权限**，
这里不掩饰这一点。

**7. 一次性事件的 `started_at` 与 `ended_at` 同值。**
这样"睡眠时长"的统计天然不会把喂奶算进去，不用在统计时再按 `kind` 分支过滤一遍。

## 依赖

| 依赖 | 用途 |
|---|---|
| `brick_db` | 加密 SQLite（SQLCipher），事件表的唯一存储 |
| `brick_secrets` | 库口令 / 设备标识（Keystore / Keychain / 0600 文件） |
| `brick_log` | 记录失败必须可观测，正式版不静默 |
| `brick_ui` | `BrickTheme`、间距 |
| `brick_file`（仅 JVM） | 桌面 SecretStore 的目录 |

## 还没做

- 生长曲线（身高/体重/头围）与疫苗计划：数据结构容纳得下，UI 未做。
- 周摘要 PDF（给自己和医生看的报告）：计划走 Pandoc 流水线，先出桌面端。
- 家庭成员账号 + 服务端增量同步（v2）。
- 导出/导入的 UI 入口：逻辑与测试已就绪，入口因 clipboard API 的平台差异暂缓。
