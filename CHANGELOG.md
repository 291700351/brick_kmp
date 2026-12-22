# Changelog

遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。`0.x` 期间仍可能有破坏性变更，会在这里标明 **BREAKING**。

## [0.1.0] - 未发布（master 当前状态）

首个可用版本：15 个基础库 + 可跑通的演示 App（登录 / 分页 / 图片）+ 一个能当后端用的 `:server`，
212 个单元测试（packages 187 + `app/shared` 4 + `brick_db` 6 + `:server` 15）+ 本地 / GitHub Packages / Central 三条发布出口。

尚未打 tag：发布前要先在 Central Portal 认领 namespace，并确认 GPG 密钥可用。

新增多 app 聚合：`apps/<名字>/` 下一个目录一个完整应用（`core` + `features/*` + `shared` + 四宿主），
骨架在 `templates/app`、生成脚本 `scripts/new-app.sh`，依赖全是本地 `project(":brick_*_")`，改库立即生效。

### 分层

| 模块               | 职责                                                                                  |
|--------------------|---------------------------------------------------------------------------------------|
| `brick-foundation` | `ApiResponse` / `AppException` / `ResultStatus` / `LoadMoreState` / `ExceptionMapper` |
| `brick-network`    | Ktor 客户端、`apiCall` / `apiOk` / `apiValue`、`KtorExceptionMapper`、`BrickAuth`      |
| `brick-repo`       | `Repository`、`safeCall*`、`RetryPolicy`、`cacheThenRemote`、`SingleFlight`、`Page`   |
| `brick-vm`         | `BaseViewModel`、`RefreshViewModel`、`PagingViewModel`、`StatusSource`                |
| `brick-storage`    | `KeyValueStore` 四平台实现、`JsonCache`、`MemoryCache`                                |
| `brick-datastore`  | DataStore 适配、类型化偏好、Flow 监听                                                  |
| `brick-secrets`    | 口令托管：Keystore / Keychain / 0600 文件（给 `brick_db` 与登录态用）                   |
| `brick-log`        | 日志出口 + 脱敏（token / 口令不进日志，零依赖）                                        |
| `brick-session`    | 登录态：token 落 secrets、刷新单飞、登出清理顺序                                       |
| `brick-file`       | 平台目录 + 原子写（files / cache / temp，kotlinx-io）                                  |
| `brick-config`     | 运行时配置：`baseUrl` 归一化、环境 → 日志阈值                                          |
| `brick-db`         | 加密 SQLite（SQLCipher）、版本化迁移、口令生成（android / jvm / ios）                   |
| `brick-ui`         | 四态渲染、`StatusBanner`、下拉刷新容器                                                 |
| `brick-image`      | Coil 3 薄封装：磁盘 / 内存缓存，图片与接口共用同一个 Ktor 引擎                         |
| `brick-page`       | `EventChannel`、`PagingList`、`PageContent`、`PagingPage`                             |

### 关键约定（改动它们就是 BREAKING）

- 错误码三段式：正数 = 后端业务码；`-599..-100` = `-HTTP 状态码`；`-1..-5` = SDK 内部码
- `ResultStatus<T>` 是唯一状态类型，页面直接消费 `StateFlow<ResultStatus<T>>`
- `ResultStatus.Loading` 只表示"首次加载且无数据"，刷新进度用独立的 `refreshing: Boolean`
- 组件层（`brick_ui`）只收已成文的 `String` 提示语，不收 `AppException`
- 没有下一页时 `fetchNext()` 返回 `ResultStatus.Empty`，不返回 `Success(emptyList())`
- 地址只有一个来源：`AppConfig.baseUrl`（feature 里不写第二份常量）
- 重试只发生在网络异常（NETWORK / TIMEOUT）：5xx 与 4xx 一次就返回，不重试

### 已知限制

- **无 `iosX64` 目标**：`org.jetbrains.androidx.lifecycle:lifecycle-viewmodel` 的 iosX64 变体在 Maven 不存在（404），Intel Mac 模拟器不可用
- **`brick_db` 没有 web 变体**；它的单元测试进程要 JDK 21（sqlx4k 是 Java 21 字节码，build 里已给 `Test` 配了 launcher）
- **`JsonCache` 只有 TTL、没有容量上限**：不要用动态 key（如 `order_$id`）建大量实例，否则磁盘会持续增长
- **android 平台实现仍未在 CI 上验证**：CI 跑 jvm 测试 + iOS klib 编译 + `assembleDebug`，不跑 android / iOS 的测试
- 二进制兼容校验暂无可用方案：`binary-compatibility-validator 0.18.2` 在 Gradle 9.9.4 上不注册任务
- Central namespace 尚未认领：`io.github.lee.brick.kmp` 需要先用 GitHub 账号验证，否则 bundle 会被打回
