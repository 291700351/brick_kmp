package io.github.lee.brick.kmp.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ResultStatus

/**
 * 四态渲染 + 下拉刷新，是 [ResultStatusContent] 和 VM 层 `RefreshViewModel` 的接线。
 *
 * ```kotlin
 * val state by vm.state.collectAsStateWithLifecycle()
 * val refreshing by vm.refreshing.collectAsStateWithLifecycle()
 *
 * RefreshableStatusContent(
 *     status = state,
 *     refreshing = refreshing,
 *     onRefresh = vm::refresh,
 * ) { orders -> OrderList(orders) }
 * ```
 *
 * 为什么刷新进度要单独一个参数，而不是用 `ResultStatus.Loading`：
 * 那个是 `data object`，一用就把 state 打成 Loading，列表会闪一下空白。
 * `refreshing: Boolean` 只让小转圈转，内容不动。
 *
 * @param onRetry 失败态的重试，默认等同于 [onRefresh]。
 * @param failure 错误态插槽，入参是完整 [AppException]；只显示文案就取 `it.msg`。
 */
@Composable
fun <T> RefreshableStatusContent(
    status: ResultStatus<T>,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = onRefresh,
    loading: @Composable () -> Unit = { DefaultLoading() },
    empty: @Composable () -> Unit = { DefaultEmpty() },
    failure: @Composable (error: AppException) -> Unit = { DefaultFailure(it.msg, onRetry) },
    content: @Composable (T) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        Box {
            ResultStatusContent(
                status = status,
                onRetry = onRetry,
                loading = loading,
                empty = empty,
                failure = failure,
                content = content,
            )
        }
    }
}
