package io.github.lee.kmp.apps.brick.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 字阶：在 M3 默认字阶上做**中文可读性微调**，不换字体。
 *
 * 为什么不自带字体文件：中文字体动辄 3~8MB，Web 首屏和 iOS 包体都要为它让路，
 * 商用还牵扯授权。默认字体（Android Roboto+思源、iOS PingFang、Windows 微软雅黑）已经够用，
 * 需要品牌字形时再引 `compose-resources` 的字体资源，改动集中在这一个文件。
 *
 * 调了什么：
 * - 行高加大到 1.5 倍左右（汉字没有西文的 x-height 视觉补偿，默认行高偏挤）；
 * - 标题类加 `SemiBold`（中文 Medium 在小字号下几乎看不出）；
 * - `bodySmall` 保证 18sp 行高，`brick_ui` 的空态/错误文案用它。
 */
internal val BrickTypography: Typography = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.copy(lineHeight = 20.sp),
        bodySmall = base.bodySmall.copy(lineHeight = 18.sp),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
    )
}
