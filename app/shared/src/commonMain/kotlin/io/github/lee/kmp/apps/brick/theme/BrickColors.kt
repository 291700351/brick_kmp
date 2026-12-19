package io.github.lee.kmp.apps.brick.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 色板：**一套品牌色，两套明暗**。
 *
 * 只写需要改的槽位，其余走 [lightColorScheme] / [darkColorScheme] 的默认值——
 * 手写全部 30 多个槽位，M3 升级新增槽位时必然漏。
 *
 * 关键约束（来自 `brick_ui` / `brick_page` 的审计）：基础库只用 8 个**语义 token** 渲染，
 * 它们必须在这里给出明确值，否则 UI 会静默落到 M3 默认紫：
 * `error` / `errorContainer` / `onErrorContainer` / `onSurfaceVariant` / `outline`、
 * 以及 `typography` 的 `bodyMedium` / `bodySmall` / `titleMedium`。
 *
 * 不做动态取色（Android 12+ 的 wallpaper 取色）：品牌色优先，
 * 且动态色会让产品在不同设备上长得不一样，排查截图问题时很难对齐。
 */

//== 品牌色 =================================================================
// 换品牌只改这 6 个：primary / primaryContainer / onPrimaryContainer，
// 以及下面 dark 对应的三个。其余是中性灰阶，跟着一起调即可。
private val BrandBlue = Color(0xFF175CD3)
private val BrandBlueContainer = Color(0xFFE8F0FE)
private val BrandBlueContainerDark = Color(0xFF10305F)
private val BrandBlueLight = Color(0xFF84ADFF)   // 深色模式下的 primary：亮一档才够对比度

internal val BrickLightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = BrandBlueContainer,
    onPrimaryContainer = Color(0xFF0B3A85),

    secondary = Color(0xFF475467),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDF0F4),
    onSecondaryContainer = Color(0xFF344054),

    tertiary = Color(0xFF0E9384),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9F2EF),
    onTertiaryContainer = Color(0xFF08574F),

    // 错误色不自造：M3 的 error 家族就够，brick_ui 的 DefaultFailure 直接吃它
    error = Color(0xFFD92D20),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A),

    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFF2F4F7),
    onSurfaceVariant = Color(0xFF475467),

    outline = Color(0xFFD0D5DD),
    outlineVariant = Color(0xFFEAECF0),

    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF1D2939),
    inverseOnSurface = Color(0xFFF9FAFB),
    inversePrimary = BrandBlueLight,
)

internal val BrickDarkColorScheme = darkColorScheme(
    primary = BrandBlueLight,
    onPrimary = Color(0xFF0B3A85),
    primaryContainer = BrandBlueContainerDark,
    onPrimaryContainer = Color(0xFFD6E4FF),

    secondary = Color(0xFF98A2B3),
    onSecondary = Color(0xFF1D2939),
    secondaryContainer = Color(0xFF344054),
    onSecondaryContainer = Color(0xFFEAECF0),

    tertiary = Color(0xFF5FD9CB),
    onTertiary = Color(0xFF04322E),
    tertiaryContainer = Color(0xFF0A4F49),
    onTertiaryContainer = Color(0xFFD9F2EF),

    error = Color(0xFFFDA29B),
    onError = Color(0xFF55160F),
    errorContainer = Color(0xFF7A271A),
    onErrorContainer = Color(0xFFFEE4E2),

    background = Color(0xFF0C111D),
    onBackground = Color(0xFFF5F5F6),
    surface = Color(0xFF101828),
    onSurface = Color(0xFFF5F5F6),
    surfaceVariant = Color(0xFF1D2939),
    onSurfaceVariant = Color(0xFF98A2B3),

    outline = Color(0xFF475467),
    outlineVariant = Color(0xFF344054),

    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFF5F5F6),
    inverseOnSurface = Color(0xFF1D2939),
    inversePrimary = BrandBlue,
)
