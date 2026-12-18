package io.github.lee.brick.kmp.page

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.lee.brick.kmp.ui.DefaultEmpty
import io.github.lee.brick.kmp.vm.PagingViewModel

/**
 * 列表页的一行调用：四态 + 提示条 + 下拉刷新 + 触底加载，全接好了。
 *
 * ```kotlin
 * @Composable
 * fun OrderScreen(vm: OrderViewModel) {
 *     OnEvents(vm.events) { event -> ... }
 *     PagingPage(vm) { order -> OrderRow(order) }
 * }
 * ```
 *
 * 不需要分页就用 `PageContent(vm)`，两者只差底部那层加载状态。
 *
 * @param key 稳定的 item key（一般传 `{ it.id }`）。**不传的话中途插入会导致列表跳动**，
 *   但 `PagingViewModel.keyOf` 已经做过数据层去重，这里传不传不会引发 `LazyColumn` 崩溃。
 * @param threshold 距底部还剩几条开始加载，默认 3。
 */
@Composable
fun <T> PagingPage(
    vm: PagingViewModel<T>,
    modifier: Modifier = Modifier,
    onDismissWarning: () -> Unit = vm::dismissWarning,
    listState: LazyListState = rememberLazyListState(),
    threshold: Int = 3,
    key: ((T) -> Any)? = null,
    empty: @Composable () -> Unit = { DefaultEmpty() },
    itemContent: @Composable (T) -> Unit,
) {
    val loadMore by vm.loadMore.collectAsState()

    PageContent(
        vm = vm,
        modifier = modifier,
        onDismissWarning = onDismissWarning,
        empty = empty,
    ) { items ->
        PagingList(
            items = items,
            loadMore = loadMore,
            onLoadMore = vm::loadMore,
            listState = listState,
            threshold = threshold,
            key = key,
            itemContent = itemContent,
        )
    }
}
