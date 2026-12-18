package io.github.lee.brick.kmp.vm

import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * 界面能从 VM 拿到的最小契约。
 *
 * 为什么要有这层接口：`brick_page` 的 `PageContent` 需要"状态 + 刷新 + 关提示条"三样，
 * 但它不该绑死某个基类。页面用 [RefreshViewModel]、列表页用 `PagingViewModel`、
 * 甚至是原生 `ViewModel` 自己实现的，只要实现这个接口，`PageContent` 都收。
 *
 * 刻意只有 4 个成员：加一个方法，所有实现类都得跟着改一遍。
 */
interface StatusSource<T> {

    /** 当前状态。首屏是 `Loading`，之后是 `Success` / `Empty` / `Failure`。 */
    val state: StateFlow<ResultStatus<T>>

    /** 下拉刷新进行中。**不要**用 `ResultStatus.Loading` 表达刷新，那会把状态打回 Loading，列表闪一下空白。 */
    val refreshing: StateFlow<Boolean>

    /** 刷新。失败态的重试也走它。 */
    fun refresh()

    /** 关掉顶部提示条：只清 `Success.warning`，数据和滚动位置都不动。 */
    fun dismissWarning() {}
}
