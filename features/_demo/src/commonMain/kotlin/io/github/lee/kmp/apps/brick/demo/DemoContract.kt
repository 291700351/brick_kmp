package io.github.lee.kmp.apps.brick.demo

import kotlinx.serialization.Serializable

/**
 * feature 与后端之间的契约：**只放在 feature 内部**，不要提到 `:core`。
 *
 * 理由：契约是这一屏的事，提到 core 会让每个 feature 都跟别人的字段变更一起重编。
 * 真的需要跨 feature 共享（比如订单要被支付页引用），那时候再提到 `:core`。
 */
@Serializable
data class DemoItem(
    val id: String,
    val title: String,
    /**
     * 封面地址。给默认值是为了**旧响应还能解**：后端某个环境少下发这个字段时，
     * 列表退化成"没有封面"，而不是整页 `SerializationException`。
     */
    val coverUrl: String = "",
)

/** 分页信封的 data 段。`nextCursor == null` 表示没有下一页。 */
@Serializable
data class DemoPageDto(
    val items: List<DemoItem> = emptyList(),
    val nextCursor: String? = null,
)
