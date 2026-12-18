package io.github.lee.brick.kmp.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * 基于 androidx.lifecycle.ViewModel 的薄封装（KMP 版对应 org.jetbrains.androidx.lifecycle）。
 *
 * 只解决两件事：漏网异常不炸 App、Flow 到 StateFlow 的统一转换。
 * 生命周期、取消、SavedStateHandle 全部交给原生 ViewModel，不自研。
 */
abstract class BaseViewModel : ViewModel() {

    /** 包一层 try/catch：Repo 层已把业务/网络异常收敛成 ResultStatus，这里只兜编程错误。 */
    protected fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onUnhandled(e)
        }
    }

    /** 子类可覆写做埋点/上报，默认吞掉但不抛出。 */
    protected open fun onUnhandled(e: Exception) {}

    /**
     * Repo 的 Flow（如 cacheThenRemote）→ UI 可订阅状态。
     *
     * stopTimeoutMillis 默认 5s：切后台再回来不会重新拉取，超过 5s 才重新订阅。
     * 注意重新订阅会让 cacheThenRemote 重跑一遍（缓存→远端），对 SWR 是可接受的"回来就刷新"。
     */
    protected fun <T> Flow<ResultStatus<T>>.asState(
        initial: ResultStatus<T> = ResultStatus.Loading,
        stopTimeoutMillis: Long = 5_000,
    ): StateFlow<ResultStatus<T>> = stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis),
        initialValue = initial,
    )
}
