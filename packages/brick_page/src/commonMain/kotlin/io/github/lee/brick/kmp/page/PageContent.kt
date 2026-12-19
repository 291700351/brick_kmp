package io.github.lee.brick.kmp.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.warningOrNull
import io.github.lee.brick.kmp.ui.DefaultEmpty
import io.github.lee.brick.kmp.ui.DefaultFailure
import io.github.lee.brick.kmp.ui.DefaultLoading
import io.github.lee.brick.kmp.ui.RefreshableStatusContent
import io.github.lee.brick.kmp.ui.StatusBanner
import io.github.lee.brick.kmp.vm.StatusSource

/**
 * 一屏的标准骨架：顶部提示条 + 四态 + 下拉刷新。
 *
 * 把 `brick_ui` 的三个组件和 VM 的三个信号拼成一次调用，省掉每个页面抄同样六行。
 * **只做拼装，不创建 VM、不管导航、不定布局**——VM 从外面传进来，跳转由调用方处理。
 *
 * ```kotlin
 * @Composable
 * fun OrderScreen(vm: OrderViewModel, onOpenDetail: (String) -> Unit) {
 *     OnEvents(vm.events) { event -> when (event) { ... } }
 *     PagingPage(vm) { order -> OrderRow(order) }
 * }
 * ```
 *
 * 两种重载：
 * - [PageContent] `(vm = ...)`：收任何 `StatusSource`（`RefreshViewModel` / `PagingViewModel` / 自己实现的）
 * - 同名的 values 版：只收 `ResultStatus` 和几个回调，给直接用原生 `ViewModel` 的页面
 *
 * 列表页用 `PagingPage`，它把 `PageContent` + `PagingList` 也拼好了。
 *
 * @param onDismissWarning 提示条的关闭回调。`RefreshViewModel` / `PagingViewModel` 都实现了
 *   `dismissWarning()`，直接传 `vm::dismissWarning` 即可。
 */
@Composable
fun <T> PageContent(
    vm: StatusSource<T>,
    modifier: Modifier = Modifier,
    onDismissWarning: () -> Unit = {},
    loading: @Composable () -> Unit = { DefaultLoading() },
    empty: @Composable () -> Unit = { DefaultEmpty() },
    failure: @Composable (error: AppException) -> Unit = { DefaultFailure(it.msg, vm::refresh) },
    content: @Composable (T) -> Unit,
) {
    val status by vm.state.collectAsState()
    val refreshing by vm.refreshing.collectAsState()

    PageContent(
        status = status,
        modifier = modifier,
        refreshing = refreshing,
        onRefresh = vm::refresh,
        onRetry = vm::refresh,
        onDismissWarning = onDismissWarning,
        loading = loading,
        empty = empty,
        failure = failure,
        content = content,
    )
}

/**
 * values 版：不依赖任何 VM 类型。
 *
 * 页面用原生 `androidx.lifecycle.ViewModel` 或自管状态时走这个，
 * 用完 `brick_page` 也不必被 `brick_vm` 的类型绑住。
 *
 * @param status 当前四态状态。
 * @param refreshing 下拉刷新进行中。**不要**用 `ResultStatus.Loading` 表达刷新，
 *   那会把 state 打成 Loading，列表闪一下空白。
 * @param onRetry 失败态的重试，默认等同 [onRefresh]。
 * @param failure 错误态插槽，入参是完整 [AppException]；要按 `code` 定制就取 `it.code`。
 */
@Composable
fun <T> PageContent(
    status: ResultStatus<T>,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onRetry: () -> Unit = onRefresh,
    onDismissWarning: () -> Unit = {},
    loading: @Composable () -> Unit = { DefaultLoading() },
    empty: @Composable () -> Unit = { DefaultEmpty() },
    failure: @Composable (error: AppException) -> Unit = { DefaultFailure(it.msg, onRetry) },
    content: @Composable (T) -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // 只表达"有数据但这次刷新失败"。纯失败已由四态整屏接管，不该再叠一条提示。
        StatusBanner(
            message = status.warningOrNull?.msg,
            onDismiss = onDismissWarning,
        )
        RefreshableStatusContent(
            status = status,
            refreshing = refreshing,
            onRefresh = onRefresh,
            onRetry = onRetry,
            modifier = Modifier.fillMaxWidth().weight(1f),
            loading = loading,
            empty = empty,
            failure = failure,
            content = content,
        )
    }
}
