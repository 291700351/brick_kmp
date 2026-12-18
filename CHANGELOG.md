# Changelog

遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。`0.x` 期间仍可能有破坏性变更，会在这里标明 **BREAKING**。

## [0.1.0] - 2026-12-18

首个可用版本：七层基础库 + 132 个单元测试 + 本地发布链路。

### 分层

| 模块               | 职责                                                                                  |
|--------------------|---------------------------------------------------------------------------------------|
| `brick-foundation` | `ApiResponse` / `AppException` / `ResultStatus` / `LoadMoreState` / `ExceptionMapper` |
| `brick-network`    | Ktor 客户端、`apiCall` / `apiOk` / `apiValue`、`KtorExceptionMapper`                  |
| `brick-repo`       | `Repository`、`safeCall*`、`RetryPolicy`、`cacheThenRemote`、`SingleFlight`、`Page`   |
| `brick-vm`         | `BaseViewModel`、`RefreshViewModel`、`PagingViewModel`、`StatusSource`                |
| `brick-storage`    | `KeyValueStore` 四平台实现、`JsonCache`、`MemoryCache`                                |
| `brick-ui`         | 四态渲染、`StatusBanner`、下拉刷新容器                                                |
| `brick-page`       | `EventChannel`、`PagingList`、`PageContent`、`PagingPage`                             |

### 关键约定（改动它们就是 BREAKING）

- 错误码三段式：正数 = 后端业务码；`-599..-100` = `-HTTP 状态码`；`-1..-5` = SDK 内部码
- `ResultStatus<T>` 是唯一状态类型，页面直接消费 `StateFlow<ResultStatus<T>>`
- `ResultStatus.Loading` 只表示"首次加载且无数据"，刷新进度用独立的 `refreshing: Boolean`
- 组件层（`brick_ui`）只收已成文的 `String` 提示语，不收 `AppException`
- 没有下一页时 `fetchNext()` 返回 `ResultStatus.Empty`，不返回 `Success(emptyList())`

### 已知限制

- **无 `iosX64` 目标**：`org.jetbrains.androidx.lifecycle:lifecycle-viewmodel` 的 iosX64 变体在 Maven 不存在（404），Intel Mac 模拟器不可用
- **`JsonCache` 只有 TTL、没有容量上限**：不要用动态 key（如 `order_$id`）建大量实例，否则磁盘会持续增长
- **android / ios 平台实现未在 CI 上验证**：CI 只跑 JVM 目标与 common 逻辑
- 二进制兼容校验暂无可用方案：`binary-compatibility-validator 0.18.2` 在 Gradle 9.9.4 上不注册任务
