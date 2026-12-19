package io.github.lee.kmp.apps.brick.feature

import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.mapData
import io.github.lee.brick.kmp.vm.PagingViewModel

/**
 * 分页 VM：首载 / 下拉刷新 / 触底加载 / 去重 / 到底了，父类都实现好了。
 *
 * 子类只干两件事：管游标、把 `ResultStatus<Page<T>>` 拍平成 `ResultStatus<List<T>>`。
 *
 * 契约：**没有下一页就返回 [ResultStatus.Empty]**，不要返回 `Success(emptyList())`。
 */
class DemoViewModel(
    private val repo: DemoRepository,
) : PagingViewModel<DemoItem>() {

    private var cursor: String? = null

    override suspend fun fetchFirst(): ResultStatus<List<DemoItem>> {
        cursor = null // 必须重置，否则下拉刷新会接着上次的游标走
        val result = repo.page(cursor = null)
        cursor = (result as? ResultStatus.Success)?.data?.nextCursor
        return result.mapData { it.items }
    }

    override suspend fun fetchNext(): ResultStatus<List<DemoItem>> {
        val next = cursor ?: return ResultStatus.Empty
        val result = repo.page(next)
        cursor = (result as? ResultStatus.Success)?.data?.nextCursor
        return result.mapData { it.items }
    }

    // 开着去重：翻页期间服务端插入数据会让同一 id 回来两次，LazyColumn 的 key 冲突会直接崩
    override fun keyOf(item: DemoItem): Any = item.id
}
