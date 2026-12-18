package io.github.lee.brick.kmp.foundation

/**
 * 列表"加载更多"的状态。和 [ResultStatus] 是两件事，别混：
 *
 * - 首屏失败 → [ResultStatus.Failure]，整屏错误页
 * - 第二页失败 → [LoadMoreState.Error]，**列表照常显示**，只在底部给重试
 *
 * 第二页失败如果也走 [ResultStatus.Failure]，已经翻过的 20 条会被整屏错误页盖掉，
 * 用户得从头再翻一遍。
 *
 * 放在 foundation 而不是 UI 层：`brick_vm` 的 `PagingViewModel` 要产出它，
 * `brick_page` 的 `PagingList` 要消费它，两边都得认识这个类型。
 */
sealed interface LoadMoreState {

    /** 可以加载下一页。只有这个状态下才会触发触底加载。 */
    data object Idle : LoadMoreState

    /** 正在加载下一页，底部显示转圈。 */
    data object Loading : LoadMoreState

    /** 全部加载完了，底部显示"没有更多了"。 */
    data object End : LoadMoreState

    /** 加载下一页失败，底部给出错误和重试按钮；**已有列表不动**。 */
    data class Error(val message: String) : LoadMoreState
}
