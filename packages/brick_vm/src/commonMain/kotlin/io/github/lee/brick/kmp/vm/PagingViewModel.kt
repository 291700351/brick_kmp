package io.github.lee.brick.kmp.vm

import io.github.lee.brick.kmp.foundation.LoadMoreState
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 分页列表的基类：首载、下拉刷新、触底加载、去重、到底了，一次配齐。
 *
 * 状态拆成两个轴，别合成一个：
 *
 * | 轴 | 类型 | 管什么 |
 * |---|---|---|
 * | 首屏 | `StateFlow<ResultStatus<List<T>>>` | 有没有数据、首屏失败 |
 * | 底部 | `StateFlow<LoadMoreState>` | 能不能再要一页、下一页失败了 |
 *
 * 第二页失败只在底部提示，**已加载的列表原样保留**——否则用户翻到第 5 页、
 * 第 6 页失败，整屏变错误页，得从头再翻。
 *
 * 子类只需要实现两个取数方法，游标自己管（`String`、`Int`、时间戳都行）：
 *
 * ```kotlin
 * class OrderViewModel(private val repo: OrderRepo) : PagingViewModel<Order>() {
 *     private var cursor: String? = null
 *
 *     override suspend fun fetchFirst(): ResultStatus<List<Order>> {
 *         cursor = null                                   // 必须重置，否则刷新会接着老游标走
 *         val r = repo.page(cursor)
 *         cursor = (r as? ResultStatus.Success)?.data?.nextCursor
 *         return r.mapData { it.items }
 *     }
 *
 *     override suspend fun fetchNext(): ResultStatus<List<Order>> {
 *         if (cursor == null) return ResultStatus.Empty   // 到底了
 *         val r = repo.page(cursor)
 *         cursor = (r as? ResultStatus.Success)?.data?.nextCursor
 *         return r.mapData { it.items }
 *     }
 *
 *     override fun keyOf(item: Order): Any = item.id     // 开着去重
 * }
 * ```
 *
 * 契约：**没有下一页就返回 [ResultStatus.Empty]**，不要返回 `Success(emptyList())`——
 * 两者都能让列表停下，但 Empty 语义清楚，也不会在 UI 上闪一帧空态。
 */
abstract class PagingViewModel<T> : BaseViewModel(), StatusSource<List<T>> {

    private val _state = MutableStateFlow<ResultStatus<List<T>>>(ResultStatus.Loading)
    override val state: StateFlow<ResultStatus<List<T>>> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    override val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _loadMore = MutableStateFlow<LoadMoreState>(LoadMoreState.Idle)
    val loadMore: StateFlow<LoadMoreState> = _loadMore.asStateFlow()

    private var firstJob: Job? = null
    private var moreJob: Job? = null

    /** 取第一页。实现里要重置自己的游标。 */
    protected abstract suspend fun fetchFirst(): ResultStatus<List<T>>

    /** 取下一页。没有下一页返回 [ResultStatus.Empty]。 */
    protected abstract suspend fun fetchNext(): ResultStatus<List<T>>

    /**
     * 去重 key。返回 null 表示不去重（重载列表、时间线那种允许重复的场景）。
     *
     * 开着它的原因：翻页期间数据插入会导致服务端游标错位，同一 item 回来两次，
     * `LazyColumn` 的 key 冲突会直接崩。
     */
    protected open fun keyOf(item: T): Any? = null

    /** 首屏进入时调用：清空到 Loading 再取，避免闪上一次的旧数据。 */
    fun load() {
        firstJob?.cancel()
        moreJob?.cancel()
        _loadMore.value = LoadMoreState.Idle
        firstJob = launchSafe {
            _state.value = ResultStatus.Loading
            _state.value = fetchFirst()
        }
    }

    /** 下拉刷新：回到第一页，保留当前数据直到新数据到手。 */
    override fun refresh() {
        firstJob?.cancel()
        moreJob?.cancel()
        _loadMore.value = LoadMoreState.Idle
        firstJob = launchSafe {
            _refreshing.value = true
            try {
                val next = fetchFirst()
                _state.value = if (next is ResultStatus.Failure) {
                    val current = _state.value
                    // 有旧数据就挂 warning，不要用错误页盖掉用户正在看的内容
                    if (current is ResultStatus.Success) current.copy(warning = next.error) else next
                } else {
                    next
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /**
     * 触底加载下一页。
     *
     * 第一行那个同步守卫是必须的：UI 的触底检测在一次滚动里会连发多次回调，
     * 守卫放在协程里（异步）等于没放——中间那一段状态还是 Idle，照样打出多个请求。
     */
    fun loadMore() {
        if (_loadMore.value !is LoadMoreState.Idle) return
        _loadMore.value = LoadMoreState.Loading
        moreJob = launchSafe {
            when (val next = fetchNext()) {
                is ResultStatus.Success -> appendNext(next.data)
                // 契约：Empty 就是到底了
                ResultStatus.Empty -> _loadMore.value = LoadMoreState.End
                is ResultStatus.Failure -> _loadMore.value = LoadMoreState.Error(next.error.msg)
                // fetchNext 不该返回 Loading，真返回了就松开，别把列表卡死在转圈
                ResultStatus.Loading -> _loadMore.value = LoadMoreState.Idle
            }
        }
    }

    private fun appendNext(added: List<T>) {
        val current = _state.value
        val existing = (current as? ResultStatus.Success)?.data.orEmpty()
        val merged = mergeByKey(existing, added)
        val grew = merged.size > existing.size

        _state.value = ResultStatus.Success(merged, warning = (current as? ResultStatus.Success)?.warning)
        _loadMore.value = when {
            // 服务端反复返回重复数据时停手，否则会无限请求
            added.isNotEmpty() && !grew -> LoadMoreState.End
            added.isEmpty() -> LoadMoreState.End
            else -> LoadMoreState.Idle
        }
    }

    private fun mergeByKey(existing: List<T>, added: List<T>): List<T> {
        if (existing.isEmpty() || added.isEmpty()) return existing + added
        // 抽查一条：keyOf 返回 null 说明这个页面不开去重
        if (keyOf(added.first()) == null) return existing + added

        val seen = HashSet<Any>()
        existing.forEach { item -> keyOf(item)?.let(seen::add) }
        return existing + added.filter { item ->
            val key = keyOf(item) ?: return@filter true
            seen.add(key)
        }
    }

    /** 关掉顶部提示条：只清 warning，列表和滚动位置都不动。 */
    override fun dismissWarning() {
        updateState { if (it is ResultStatus.Success) it.copy(warning = null) else it }
    }

    /** 供子类做本地乐观更新（删除一行、点赞后即时改列表）时用。 */
    protected fun updateState(transform: (ResultStatus<List<T>>) -> ResultStatus<List<T>>) {
        _state.value = transform(_state.value)
    }

    /** 子类手动改列表（比如本地删了一条）。 */
    protected fun setItems(items: List<T>) {
        _state.value = ResultStatus.Success(items, warning = _state.value.let { (it as? ResultStatus.Success)?.warning })
    }
}
