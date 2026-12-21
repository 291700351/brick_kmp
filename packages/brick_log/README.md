# brick_log

日志出口 + 脱敏。零依赖（只碰平台自带的 `Log` / `NSLog` / `println` / `console`）。

**它存在的理由只有一个：日志里不能出现 token 和口令。** 顺手把"日志打到哪"统一掉。

## 文件构成

| 文件                     | 内容                                                             |
|--------------------------|------------------------------------------------------------------|
| `Logger.kt`              | `Logger` 接口、`LogLevel`、`d/i/w/e` 扩展、`ThresholdLogger`       |
| `Redactor.kt`            | 脱敏：登记值整串替换 + 正则打码 Authorization / 口令字段 / Cookie  |
| `BrickLog.kt`            | 全局入口：`install()` 换输出端，`addSecret()` 登记要打码的值        |
| `PlatformLogger.*.kt`    | Android `Logcat`、iOS `NSLog`、JVM stdout、Web `console`          |

## 用法

```kotlin
// 启动时一次
BrickLog.install(platformLogger(), if (isDebug) LogLevel.DEBUG else LogLevel.WARN)

// 任何地方
BrickLog.d("Demo", "打开页面 $id")
BrickLog.e("Db", "打开失败", e)

// 拿到敏感值就登记，之后所有日志里的这个值都变 ***
BrickLog.addSecret(token)
```

`brick_network` 已经接好：Ktor 自己的请求日志（URL / header / body）不再直接 `println`，
而是转给 `BrickLog`，所以也会走脱敏；`BrickAuth` 拿到 token 时会自动 `addSecret`。

## 脱敏怎么做，为什么这么做

两条路一起用，缺一条都会漏：

1. **登记过的值整串替换**。正则认不出"看起来像 UUID 的 token"，但你知道它的值，登记一次就能精确抹掉；
2. **正则兜底**：`Authorization: Bearer xxx` → `Bearer ***`、`"password":"xxx"` → `"password":"***"`、
   `Cookie: a=b` → `Cookie: ***`。这条管"值没登记过"的情况，比如随手打了个响应体。

几个刻意的取舍：

- **短于 8 字符的值不登记**。否则 `cn`、`1` 这类值会把日志打成马赛克，反而没法排查；
- **`Bearer` / `Basic` 保留**，只抹 token：日志里还能看出是哪种认证；
- **异常 message 也脱敏**，但 `cause` 原样保留（栈信息要能定位问题）；
- **默认阈值 `DEBUG`**，release 必须显式 `install(..., LogLevel.WARN)`——日志默认全开是另一种事故。

线程模型：`secrets` 是 copy-on-write 的不可变集合，读不加锁。common 里没有 `synchronized`，
与其为此写 `expect/actual` 加锁，不如让读路径永远看到"某一版完整快照"；写入只发生在启动、登录、刷新 token 这几个点。

## 测试

```bash
./gradlew :brick_log:jvmTest
```

10 个用例：登记值替换、短值不登记、`clearSecrets`、Bearer 打码、JSON 口令字段、Cookie、
`install` 换实现、阈值过滤、日志里 token 被打码、异常 message 脱敏但 cause 保留。
