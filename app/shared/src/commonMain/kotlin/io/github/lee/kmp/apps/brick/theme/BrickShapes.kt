package io.github.lee.kmp.apps.brick.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 圆角阶梯：4 / 8 / 12 / 16 / 24。
 *
 * 和 M3 默认值的差别只有 `medium = 12`（默认 12 也是 12，这里显式写出来是为了以后改品牌时有一处可调）。
 * 单独一个文件是因为圆角是最容易被页面随手写 `RoundedCornerShape(10.dp)` 打散的东西，
 * 集中成一个阶梯后，`grep -r "RoundedCornerShape(" app/` 只应该出现在这里。
 */
internal val BrickShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
