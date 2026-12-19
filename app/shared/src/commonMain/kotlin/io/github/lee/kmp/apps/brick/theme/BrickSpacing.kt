package io.github.lee.kmp.apps.brick.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 间距阶梯。**这是 M3 没给的那一半**：颜色/字体/圆角都有 token，间距没有。
 *
 * 为什么值得单独做：页面里 `padding(16.dp)` / `padding(12.dp)` / `Spacer(8.dp)` 随手写，
 * 上线后"每个页面边距都不一样"是设计走查最常见的一条。统一从 [BrickTheme.spacing] 取。
 *
 * 命名用 `xxs..xxl` 而不是数字（`space4` / `space8`），因为数字命名会诱使人在中间插
 * `space6`——阶梯一旦被插值就不再是阶梯。
 *
 * @param screenEdge 页面左右边距，列表页和详情页都用它
 * @param listItemVertical 列表项上下内边距
 */
@Immutable
data class BrickSpacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val screenEdge: Dp = 16.dp,
    val listItemVertical: Dp = 12.dp,
)

/**
 * 用 `static` 而不是普通 [compositionLocalOf]：间距在运行期不会变，
 * static 版本不做读取追踪，少一层快照开销。传不同的 spacing 需要整棵子树重组，这正是想要的。
 */
internal val LocalBrickSpacing = staticCompositionLocalOf { BrickSpacing() }
