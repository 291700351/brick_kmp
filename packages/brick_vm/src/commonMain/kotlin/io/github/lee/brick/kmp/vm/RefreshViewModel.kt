package io.github.lee.brick.kmp.vm

import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 单数据源页面的基类：首载、下拉刷新、重试三件事一次到位。
 *
 * 关键取舍：刷新时不把状态打回 Loading，而是用独立的 [refreshing] 表示，
 * 否则列表会闪一下空白。刷新失败时保留已有数据，把错误挂到 Success.warning 上，
 * UI 表现为"旧数据 + 顶部提示条"。
 */
abstract class RefreshViewModel<T> : BaseViewModel(), StatusSource<T> {

    private val _state = MutableStateFlow<ResultStatus<T>>(ResultStatus.Loading)
    override val state: StateFlow<ResultStatus<T>> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    override val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var job: Job? = null

    /** 子类实现真正的数据获取，通常直接 return 一个 Repo 方法。 */
    protected abstract suspend fun fetch(): ResultStatus<T>

    /** 首屏进入时调用：清空到 Loading 再取，避免闪出上一次的旧数据。 */
    fun load() {
        job?.cancel()
        job = launchSafe {
            _state.value = ResultStatus.Loading
            _state.value = fetch()
        }
    }

    /** 下拉刷新 / 顶部重试：保留当前数据，只用 refreshing 表示进行中。 */
    override fun refresh() {
        job?.cancel()
        job = launchSafe {
            _refreshing.value = true
            try {
                val next = fetch()
                _state.value = if (next is ResultStatus.Failure) {
                    val current = _state.value
                    if (current is ResultStatus.Success) current.copy(warning = next.error) else next
                } else {
                    next
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** 直接由 Repo 的 Flow（如 cacheThenRemote）驱动，适合需要缓存直出的页面。 */
    protected fun collectFrom(source: Flow<ResultStatus<T>>) {
        job?.cancel()
        job = launchSafe {
            source.collect { _state.value = it }
        }
    }

    /** 供子类在本地乐观更新（点赞、删除后即时改列表）时用。 */
    protected fun updateState(transform: (ResultStatus<T>) -> ResultStatus<T>) {
        _state.value = transform(_state.value)
    }

    /** 关掉顶部提示条：只清 warning，数据和滚动位置都不动。 */
    override fun dismissWarning() {
        updateState { if (it is ResultStatus.Success) it.copy(warning = null) else it }
    }
}
