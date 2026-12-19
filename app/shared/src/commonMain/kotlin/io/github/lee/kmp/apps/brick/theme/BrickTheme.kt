package io.github.lee.kmp.apps.brick.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * 设计系统入口：把颜色、字阶、圆角、间距一次性装进 Compose。
 *
 * **它不是一个包装器**——内部用的就是标准的 [MaterialTheme]，
 * 页面照常写 `MaterialTheme.colorScheme.primary`、`MaterialTheme.typography.bodyMedium`，
 * 不需要学第二套 API。这样基础库（`brick_ui` / `brick_page`）也能继续只认 M3 语义 token，
 * 不必反过来依赖 app 层。
 *
 * 间距是 M3 缺的那块，额外挂一个 [BrickSpacing]：
 * ```kotlin
 * Column(Modifier.padding(BrickTheme.spacing.screenEdge)) { ... }
 * ```
 *
 * 用法（四个宿主共用，只在最外层写一次）：
 * ```kotlin
 * BrickTheme {
 *     Scaffold { padding -> AppNavHost(...) }
 * }
 * ```
 *
 * @param darkTheme 跟随系统的深色开关；测试/截图对比时可以强制传 true
 * @param spacing 间距阶梯，默认 [BrickSpacing]；单测里可以传紧凑版本
 */
@Composable
fun BrickTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    spacing: BrickSpacing = BrickSpacing(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalBrickSpacing provides spacing) {
        MaterialTheme(
            colorScheme = if (darkTheme) BrickDarkColorScheme else BrickLightColorScheme,
            typography = BrickTypography,
            shapes = BrickShapes,
            content = content,
        )
    }
}

/**
 * 主题令牌的读取入口，和 [MaterialTheme] 对象同名同形状：`BrickTheme.spacing.lg`。
 *
 * 只放 M3 没有的东西。颜色/字体/圆角请写 `MaterialTheme.colorScheme...`，
 * 在这里再包一层 `BrickTheme.colors` 只会多一套要维护的转发。
 */
object BrickTheme {

    /** 间距阶梯，见 [BrickSpacing]。 */
    val spacing: BrickSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalBrickSpacing.current
}
