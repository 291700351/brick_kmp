package io.github.lee.kmp.apps.baby.feature.track.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lee.kmp.apps.baby.feature.track.data.TrackRepository
import io.github.lee.kmp.apps.baby.feature.track.data.TrackScreen
import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.TodaySummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 时间线一屏的状态。
 *
 * [summary] / [events] 用空值而不是 null 表示"还没加载"：首帧不该闪一下"0 次喂奶"，
 * 那是**错误信息**，不是空状态。
 */
data class TimelineUiState(
    val loading: Boolean = true,
    val summary: TodaySummary? = null,
    val events: List<BabyEvent> = emptyList(),
    val now: Long = 0L,
    /** 一次性提示（记录失败、导入结果）。UI 显示完调 [TimelineViewModel.consumeMessage]。 */
    val message: String? = null,
)

/**
 * 页面逻辑全在这里：动作 → 写库 → 重新读一遍。
 *
 * 为什么不做"本地乐观更新 + 再回填"：一次插入的延迟在 10ms 量级，读一遍比维护两套状态简单得多，
 * 而育儿记录不是聊天，没有"必须立刻看到自己气泡"的强需求。
 */
class TimelineViewModel(
    private val repository: TrackRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TimelineUiState())
    val state: StateFlow<TimelineUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            repository.load()
                .onSuccess { screen -> apply(screen) }
                .onFailure { error -> _state.update { it.copy(loading = false, message = "读取失败：${error.message}") } }
        }
    }

    fun feedBreast(side: String, minutes: Int) = act { repository.feedBreast(side, minutes) }

    fun feedBottle(millilitre: Int) = act { repository.feedBottle(millilitre) }

    fun diaper(detail: String) = act { repository.diaper(detail) }

    fun startSleep() = act { repository.startSleep() }

    fun endSleep() = act { repository.endSleep() }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun act(block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            block().onFailure { error ->
                _state.update { it.copy(message = "保存失败：${error.message}") }
            }
            refresh()
        }
    }

    private fun apply(screen: TrackScreen) {
        _state.update {
            it.copy(loading = false, summary = screen.summary, events = screen.events, now = screen.now)
        }
    }
}
