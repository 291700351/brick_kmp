# brick_config

运行时配置：一个 App 只该有这一个。`baseUrl` + 构建信息 + 环境，顺带把环境映射成日志阈值。

**它解决的是"`baseUrl` 散落十几个地方、调试包和线上包各写一份"**：环境从构建信息推导，
`url()` 负责拼路径（尾斜杠、双斜杠这些坑只在这一处修一次）。

## 文件构成

| 文件          | 内容                                                        |
|---------------|-------------------------------------------------------------|
| `AppConfig.kt`| `Environment`、`BuildInfo`、`AppConfig`（含 `url()`、`logLevel`） |

## 用法

```kotlin
val config = AppConfig(
    baseUrl = if (BuildConfig.DEBUG) "https://dev.api.test" else "https://api.test",
    buildInfo = BuildInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        isDebug = BuildConfig.DEBUG,
    ),
)

BrickLog.install(platformLogger(), config.logLevel)          // DEBUG / INFO / WARN 由环境决定
single<HttpClient> { createHttpClient(logLevel = config.logLevel, tokenProvider = get()) }
api.get(config.url("v1", "users"))
```

## 三个刻意的决定

- **`BuildInfo` 由 App 显式传，不用 `expect` 去读**。库模块的 `BuildConfig` 是库自己那个模块的，
  不是宿主 App 的；用它取版本号会静默返回错误值，比取不到更糟。传进来则编译期就能发现。
- **`baseUrl` 在构造时就归一化（吃掉尾斜杠）并校验必须 http/https**。归一化只做一次，
  `url()` 里就永远不用判断"有没有重复斜杠"；写了 `api.test` 这种相对地址会直接抛，
  而不是等到第一个请求才 404。
- **`logLevel` 由环境推导**，不在每个 App 里各写一遍 `if (debug) ... else ...`：
  调试包 `DEBUG`、预发 `INFO`、线上 `WARN`。线上只留 WARN 是硬要求——日志会带 URL 和 body。

## 边界

- 不做远程配置下发（Firebase Remote Config / 自建配置中心）——那是网络 + 缓存 + 默认值的另一套东西，
  等真有需求再接，别在这里埋半套。
- 不做 DI 注册：`AppConfig` 是普通 data-ish 对象，Koin / 手写容器都能用。

## 测试

```bash
./gradlew :brick_config:jvmTest
```

7 个用例：尾斜杠归一化（含多个斜杠）、`url()` 四种拼法不产生双斜杠、
空路径返回 baseUrl、非绝对地址/空串/`ftp://` 抛 `IllegalArgumentException`、
环境默认跟随 `isDebug`、日志阈值按环境、`isRelease` 只在 release 为真。
