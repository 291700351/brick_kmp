package io.github.lee.brick.kmp.repository

/**
 * 中性分页载体：只描述"这一页有什么、下一页从哪开始"。
 *
 * 不引 Paging3 —— 它在 KMP 上各平台支持不齐，且把加载状态、缓存、重试全塞进库内部，
 * 反而和 ResultStatus 这套语义打架。
 */
data class Page<out T>(
    val items: List<T>,
    val nextCursor: String? = null,
) {
    val hasMore: Boolean get() = nextCursor != null
    val isEmpty: Boolean get() = items.isEmpty()

    companion object {
        fun <T> empty(): Page<T> = Page(emptyList(), null)
    }
}

fun <T, R> Page<T>.mapItems(transform: (T) -> R): Page<R> =
    Page(items.map(transform), nextCursor)

/** 把一页新数据接到已有列表尾部，游标跟着更新。用于"加载更多"。 */
fun <T> Page<T>.append(next: Page<T>): Page<T> =
    Page(items + next.items, next.nextCursor)
