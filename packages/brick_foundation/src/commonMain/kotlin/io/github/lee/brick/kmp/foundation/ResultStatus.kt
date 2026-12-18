package io.github.lee.brick.kmp.foundation

/**
 * 全库唯一的"调用结果"类型：一次接口调用从发起到渲染，只在这一种类型里流转。
 *
 * 四个状态是显式的，不靠 `data == null` / `error == null` 隐式推断：
 *
 * | 状态 | 含义 | 界面表现 |
 * |---|---|---|
 * | [Loading] | 首次加载中，还没有任何数据可展示 | 骨架屏 / 转圈 |
 * | [Success] | 拿到数据（可能同时带 [Success.warning]） | 正常内容，有 warning 时顶部提示条 |
 * | [Empty] | 调用成功但没有数据 | 空态插画 + 文案 |
 * | [Failure] | 调用失败，没有可用数据 | 错误态 + 重试按钮 |
 *
 * 典型流转（缓存优先 + 远端刷新，见 `brick_repo` 的 `cacheThenRemote`）：
 * ```
 * Loading → Success(缓存) → Success(远端新数据)
 *                        ↘ Success(缓存, warning = 远端错误)
 * ```
 *
 * 刻意保持 `out T`：`Failure` / `Empty` / `Loading` 不携带 T，可以安全地向上转型。
 * 判断类型时写 `is ResultStatus.Success`，不要写 `is ResultStatus.Success<T>`（泛型擦除，编译不过）。
 */
sealed class ResultStatus<out T> {

    /**
     * 首次加载中。
     *
     * 刷新进行中不要用它——已有数据会闪一下空白。刷新进度放 `RefreshViewModel.refreshing`。
     */
    data object Loading : ResultStatus<Nothing>()

    /**
     * 成功。
     *
     * @param data 实际数据。
     * @param warning 有数据但这次刷新失败时携带的错误（"旧数据 + 提示条"）；null 表示完全成功。
     */
    data class Success<T>(val data: T, val warning: AppException? = null) : ResultStatus<T>()

    /** 调用成功但没有数据（列表为空、查询无结果）。和 [Failure] 是两回事，界面不该显示错误。 */
    data object Empty : ResultStatus<Nothing>()

    /** 调用失败且没有可用数据。token 失效也落在这里（`code == -401`）。 */
    data class Failure(val error: AppException) : ResultStatus<Nothing>()
}


//==Desc:=================================================================
// 下面一组扩展属性是给业务代码省 when 分支用的。
// 注意：它们是扩展属性而非成员，**每个文件都要单独 import**，否则 Unresolved reference。


/** 只在成功时有值，其余状态一律 null。 */
val <T> ResultStatus<T>.data: T? get() = (this as? ResultStatus.Success)?.data

/** 失败时取异常，其余状态 null。⚠️ 不要用它判断"有没有错误提示"，那要看 [warningOrNull]。 */
val ResultStatus<*>.error: AppException? get() = (this as? ResultStatus.Failure)?.error

/** 有数据但刷新失败时的错误，用于顶部提示条；纯失败状态返回 null。 */
val <T> ResultStatus<T>.warningOrNull: AppException? get() = (this as? ResultStatus.Success)?.warning

val <T> ResultStatus<T>.isLoading: Boolean get() = this is ResultStatus.Loading
val <T> ResultStatus<T>.isSuccess: Boolean get() = this is ResultStatus.Success
val <T> ResultStatus<T>.isEmpty: Boolean get() = this is ResultStatus.Empty
val <T> ResultStatus<T>.isFailure: Boolean get() = this is ResultStatus.Failure


/**
 * 只变换成功分支的数据，其余状态原样透传：
 * [ResultStatus.Failure] 的错误、[ResultStatus.Success] 的 warning 都不会丢。
 */
inline fun <T, R> ResultStatus<T>.mapData(transform: (T) -> R): ResultStatus<R> = when (this) {
    is ResultStatus.Success -> ResultStatus.Success(transform(data), warning)
    is ResultStatus.Failure -> this
    ResultStatus.Empty -> ResultStatus.Empty
    ResultStatus.Loading -> ResultStatus.Loading
}
