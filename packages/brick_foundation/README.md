# brick_foundation

整个 SDK 的底座：**定义"一次调用只有一种状态"**。没有网络、没有协程、没有平台代码依赖
（只依赖 `kotlinx-serialization` 和 `kotlinx-io`）。

## 文件构成

| 文件                 | 内容                                                                                                     |
|----------------------|----------------------------------------------------------------------------------------------------------|
| `ApiResponse.kt`     | 后端统一信封 + `checkOk()` / `requireData()` / `toStatus()`                                              |
| `AppException.kt`    | 唯一异常类型                                                                                             |
| `ExceptionMapper.kt` | `ErrorCode`、`ExceptionMapper`、`DefaultExceptionMapper`、`mapPlatformException`（expect）、`catching()` |
| `ResultStatus.kt`    | 四态状态类型 + 一组扩展属性                                                                              |

## ApiResponse：响应信封

```kotlin
@Serializable
data class ApiResponse<T>(
    val code: Int,
    @SerialName("msg") val message: String? = null,
    val data: T? = null,
)
```

```json
{"code":0,"msg":"ok","data":{ }}
```

- `code == ApiResponse.SUCCESS_CODE`（默认 `0`）为成功。**后端用 200 表示成功就改这一个常量。**
- `checkOk()`：业务失败抛 `AppException(code, msg)`。
- `requireData()`：业务失败抛异常，`data == null` 也抛。`safeCall` 内部用它。
- `toStatus(isEmpty)`：信封 → `ResultStatus`，给非 suspend 场景（缓存回填）用。

## 错误码：三段式，不要混

| 区间         | 来源                        | 例子                 | 谁会产出                            |
|--------------|-----------------------------|----------------------|-------------------------------------|
| 正数         | 后端业务码                  | `10001` token 失效   | `ApiResponse.checkOk()`             |
| `-599..-100` | 传输层，值 = `-HTTP 状态码` | `-401`、`-500`       | `HttpResponse.requireHttpSuccess()` |
| `-1..-5`     | SDK 内部码                  | `-3` 网络、`-4` 超时 | `ErrorCode`                         |

`ErrorCode` 五个值：

| 常量            | 值 | 含义                         |
|-----------------|----|------------------------------|
| `UNKNOWN`       | -1 | 兜底                         |
| `SERIALIZATION` | -2 | JSON 结构不符、网关返回 HTML |
| `NETWORK`       | -3 | 连接失败、DNS、SSL、连接断开 |
| `TIMEOUT`       | -4 | 请求/连接/读超时             |
| `EMPTY_BODY`    | -5 | HTTP 2xx 但响应体为空        |

这样分的直接好处：`code > 0` 一定可以拿去和后端对账，`code < 0` 一定是"没拿到正常响应"，
`RetryPolicy` 默认只重试 -3 / -4，不需要维护一张 HTTP 状态码白名单。

## AppException

```kotlin
class AppException(val code: Int, val msg: String, cause: Throwable? = null)
    : Exception(msg, cause)
```

参数名是 `msg` 而不是 `message`，与信封字段保持一致；构造时传给了 `Exception(message)`，
所以 `e.message` 也能取到同一个值。**新代码统一写 `msg =`**，`message =` 编译不过。

## ResultStatus：唯一状态类型

```kotlin
sealed class ResultStatus<out T> {
    data object Loading : ResultStatus<Nothing>()
    data class Success<T>(val data: T, val warning: AppException? = null) : ResultStatus<T>()
    data object Empty : ResultStatus<Nothing>()
    data class Failure(val error: AppException) : ResultStatus<Nothing>()
}
```

| 状态      | 含义                       | 界面表现              |
|-----------|----------------------------|-----------------------|
| `Loading` | 首次加载中                 | 骨架屏                |
| `Success` | 有数据（可能带 `warning`） | 正常内容 + 可选提示条 |
| `Empty`   | 成功但没数据               | 空态插画              |
| `Failure` | 失败且无可用数据           | 错误态 + 重试         |

`warning` 存在的理由：缓存已渲染、远端刷新失败时，发 `Failure` 会把列表清空，
不发又拿不到错误提示。`Success(data, warning = 错误)` 表达"旧数据 + 顶部提示条"。

`Loading` 刻意是 `data object`（无 tip/progress）：刷新进度属于 ViewModel 的
`refreshing: StateFlow<Boolean>`，不该靠把状态打回 `Loading` 来表达，否则列表会闪一下空白。

### 两个必须记住的坑

**1. `data` / `isLoading` / `error` 是扩展属性，不是成员。** 每个文件都要单独 import：

```kotlin
import io.github.lee.brick.kmp.foundation.data
import io.github.lee.brick.kmp.foundation.warningOrNull
```

漏了就 `Unresolved reference`。

**2. 判断类型写 `is ResultStatus.Success`，不要写 `is ResultStatus.Success<T>`。** 后者泛型擦除，编译报错。

常用扩展：

```kotlin
val <T> ResultStatus<T>.data: T?              // 只在成功时有值
val ResultStatus<*>.error: AppException?      // 只读 Failure
val <T> ResultStatus<T>.warningOrNull: AppException?  // 只读 Success.warning
val <T> ResultStatus<T>.isXxxx: Boolean
inline fun <T, R> ResultStatus<T>.mapData(transform: (T) -> R): ResultStatus<R>
```

## ExceptionMapper：异常收敛

`DefaultExceptionMapper.map()` 的判定顺序不能随意调换：

1. `AppException` → 原样返回（避免二次包装丢 code）
2. `SerializationException` → `SERIALIZATION`
3. `CancellationException` → **重新抛出**（协程取消不是错误，吞掉会让 `viewModelScope` 取消失效）
4. 平台细分异常 → `mapPlatformException`
5. `kotlinx.io.IOException` → `NETWORK`
6. 兜底 → `UNKNOWN`

平台 actual 只有 **4 份**：`androidMain`、`jvmMain`、`nativeMain`、`webMain`。

- `androidMain` / `jvmMain`：识别 `UnknownHostException`、`SocketTimeoutException`、`ConnectException`、`SSLException`、`SocketException`
- `nativeMain`：故意返回 `null`。Kotlin/Native 拿不到 `NSError`（ObjC 的 `NSError**` 不以 Throwable 冒泡），
  但 Ktor 的 Darwin / Curl 引擎已经把 `NSURLError` 包成 `IOException`，第 5 步已经接住
- `webMain`：返回 `null`，浏览器抛的是 `DOMException`

⚠️ **不要给 `appleMain`、`iosMain` 再写 actual**，会与 `nativeMain` 的声明重复冲突。
`nativeMain` 一份 actual 能同时覆盖 linuxX64 / linuxArm64 / iOS 全部原生目标。

## 快速自测

```bash
./gradlew :brick_foundation:compileKotlinJvm
```

## `LoadMoreState`（分页状态）

`Idle` / `Loading` / `End` / `Error(message)` 四态，和 `ResultStatus` 是两件事：

- 首屏失败 → `ResultStatus.Failure`，整屏错误页
- 第二页失败 → `LoadMoreState.Error`，**列表照常显示**，只在底部给重试

放在这里而不是 UI 层，是因为 `brick_vm.PagingViewModel` 产出它、`brick_page.PagingList` 消费它。
