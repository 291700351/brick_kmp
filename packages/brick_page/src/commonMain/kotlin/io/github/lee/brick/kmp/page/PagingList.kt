package io.github.lee.brick.kmp.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 触底加载的三种非空闲态。
 *
 * 和 `brick_repo` 的 `Page.nextCursor` 对应：`hasMore == false` 时置 [End]，别让列表无限空转。
 */
sealed interface LoadMoreState {

    /** 可以加载下一页。只有这个状态下才会触发 [PagingList] 的 `onLoadMore`。 */
    data object Idle : LoadMoreState

    /** 正在加载下一页，底部显示转圈。 */
    data object Loading : LoadMoreState

    /** 全部加载完了，底部显示"没有更多了"。 */
    data object End : LoadMoreState

    /** 加载下一页失败，底部给出错误和重试按钮；**已有列表不动**。 */
    data class Error(val message: String) : LoadMoreState
}

/**
 * 分页列表：一个 `LazyColumn` + 底部状态栏 + 触底自动加载。
 *
 * 去重逻辑是这个组件的全部价值，三处都在：
 *
 * 1. **只在 [LoadMoreState.Idle] 时触发**。滚动到底会连续发出多次可见项变更，
 *    不加这个守卫就会一次滚动打出五六个请求。
 * 2. **`snapshotFlow` + `distinctUntilChanged`**：(可见末位下标, 总数) 不变就不重复回调。
 *    用 `LaunchedEffect(shouldLoad)` 那种写法，`shouldLoad` 一直是 true 时就再也不会触发。
 * 3. **加载完再判断一次**。一页数据填不满屏幕时不会产生新的滚动事件，
 *    靠总数变化重新评估才能自动接上第二页。
 *
 * 服务端游标、去重（同一个 id 回来两次）、请求合并仍由 `brick_repo` 的 `Page.append` 与
 * `SingleFlight` 负责，这里只管"什么时候该要下一页"。
 *
 * @param items 已累计的列表数据（通常来自 `Page.items`）。
 * @param loadMore 当前加载更多状态，由 VM 维护。
 * @param onLoadMore 触发加载下一页；实现里同步把状态切成 [LoadMoreState.Loading]。
 * @param threshold 距底部还剩几条就开始加载，默认 3。
 * @param key 稳定的 item key（一般传 `{ it.id }`），不加会导致插入后列表跳动。
 */
@Composable
fun <T> PagingList(
    items: List<T>,
    loadMore: LoadMoreState,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    threshold: Int = 3,
    key: ((T) -> Any)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val currentLoadMore by rememberUpdatedState(loadMore)

    LaunchedEffect(listState, threshold) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total == 0) return@collect
                val nearEnd = lastVisible >= total - 1 - threshold
                if (nearEnd && currentLoadMore is LoadMoreState.Idle) currentOnLoadMore()
            }
    }

    LazyColumn(modifier = modifier, state = listState) {
        items(items, key = key) { item -> itemContent(item) }
        if (items.isNotEmpty()) {
            item { LoadMoreFooter(loadMore, onLoadMore) }
        }
    }
}

/** 列表底部状态栏：转圈 / 错误重试 / 到底了。空列表时不显示（空态交给 `page` 的四态）。 */
@Composable
private fun LoadMoreFooter(
    loadMore: LoadMoreState,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (loadMore) {
            LoadMoreState.Idle, LoadMoreState.End -> Text(
                text = if (loadMore is LoadMoreState.End) "没有更多了" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
            )

            LoadMoreState.Loading -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "加载中",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            is LoadMoreState.Error -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = loadMore.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onLoadMore) { Text("重试") }
            }
        }
    }
}
