package io.github.lee.brick.kmp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.data

/**
 * 把 [ResultStatus] 的四态渲染成界面。**覆盖式**，不是替换式。
 *
 * [failure] 插槽收的是 [AppException] 而不是 `String`：插槽是页面最后一次能拿到 `code` 的地方，
 * 在这里收窄成字符串就再也回不去了（没法按 -403 / -5 换文案或插图）。
 * 默认实现负责收窄一次——`DefaultFailure(it.msg, onRetry)`，因为 [DefaultFailure] 只做显示，
 * 不该认识错误码。
 *
 * 但**别用这个插槽做跳转**：会话失效（-401）该走 `EventChannel` 的一次性事件或网络层全局拦截，
 * 在错误页里跳登录会让每个页面都被迫抄同一段判断。
 *
 * 关键行为：数据一旦到位，[content] 子树就常驻，`Loading` 和 `Failure` 不会销毁它。
 *
 * 为什么这么做：`brick_repo` 的 `cacheThenRemote` 约定"远端失败不抹掉已展示数据"，
 * 如果 UI 层用 `when` 替换式渲染，刷新失败时 content 会被销毁重建，
 * 滚动位置、输入框内容、展开的卡片全部丢失——repo 层的语义就白设计了。
 *
 * 所以：
 * - 有数据时 → 只渲染 content，刷新进度交给 `PullToRefreshBox`（见 [RefreshableStatusContent]）
 * - 无数据且 Loading → 整屏 loading
 * - 无数据且 Empty → 整屏空态
 * - 无数据且 Failure → 整屏错误态
 *
 * 有数据但刷新失败（`Success(data, warning != null)`）的错误提示**不在这里**，
 * 交给 [StatusBanner]，否则会在内容上盖一层错误页。
 *
 * @param onRetry 失败态的重试回调，默认注入到 [failure] 的默认实现里。
 * @param failure 错误态插槽，入参是完整异常（想按 `code` 定制就取 `it.code`，只想显示就取 `it.msg`）。
 */
@Composable
fun <T> ResultStatusContent(
    status: ResultStatus<T>,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    loading: @Composable () -> Unit = { DefaultLoading() },
    empty: @Composable () -> Unit = { DefaultEmpty() },
    failure: @Composable (error: AppException) -> Unit = { DefaultFailure(it.msg, onRetry) },
    content: @Composable (T) -> Unit,
) {
    Box(modifier) {
        val data = status.data
        if (data != null) {
            content(data)
        } else when (status) {
            ResultStatus.Loading -> loading()
            ResultStatus.Empty -> empty()
            is ResultStatus.Failure -> failure(status.error)
            // Success 必然带 data，data == null 时不可能到这里
            is ResultStatus.Success -> Unit
        }
    }
}
