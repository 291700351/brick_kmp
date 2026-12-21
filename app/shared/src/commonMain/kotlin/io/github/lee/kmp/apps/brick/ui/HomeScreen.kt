package io.github.lee.kmp.apps.brick.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import io.github.lee.kmp.apps.brick.auth.SessionCard

/**
 * 占位首页：一屏看完 [BrickTheme] 给出的设计系统——色板、字阶、圆角、间距，
 * 底部一个按钮跳到 `features/demo`，用来验证"页面 → 回调 → AppRoot navigate"这条链路。
 *
 * 真首页落地时，把 `AppRoot` 里 `composable(AppRoutes.HOME)` 换成 `homeScreen(...)` 并删掉这个文件。
 *
 * 注意这里**没有一处硬编码颜色或 `16.dp`**：颜色/字体/圆角走 `MaterialTheme`，间距走 `BrickTheme.spacing`。
 */
@Composable
internal fun HomeScreen(
    onOpenDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = BrickTheme.spacing

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenEdge, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text("Brick KMP", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "设计系统自检：颜色、字阶、圆角、间距全部来自 BrickTheme",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 会话面板：当前登录态 + 调一次受保护接口 + 退出登录。
        // 放在首页是刻意的——这条链路（token → 401 → 刷新 → 重放）平时藏在网络层里，
        // 只有摆到界面上才验收得了
        SessionCard()

        Button(onClick = onOpenDemo, modifier = Modifier.fillMaxWidth()) {
            Text("打开演示页（features/demo）")
        }

        Section("颜色") {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                Swatch("primary", MaterialTheme.colorScheme.primary)
                Swatch("tertiary", MaterialTheme.colorScheme.tertiary)
                Swatch("error", MaterialTheme.colorScheme.error)
                Swatch("errorC", MaterialTheme.colorScheme.errorContainer)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                Swatch("surfaceV", MaterialTheme.colorScheme.surfaceVariant)
                Swatch("outline", MaterialTheme.colorScheme.outline)
                Swatch("onSurfV", MaterialTheme.colorScheme.onSurfaceVariant)
                Swatch("inverse", MaterialTheme.colorScheme.inverseSurface)
            }
        }

        Section("字阶") {
            TypeRow("headlineSmall", MaterialTheme.typography.headlineSmall)
            TypeRow("titleLarge", MaterialTheme.typography.titleLarge)
            TypeRow("titleMedium", MaterialTheme.typography.titleMedium)
            TypeRow("bodyMedium", MaterialTheme.typography.bodyMedium)
            TypeRow("bodySmall", MaterialTheme.typography.bodySmall)
            TypeRow("labelLarge", MaterialTheme.typography.labelLarge)
        }

        Section("圆角") {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                ShapeChip("small", MaterialTheme.shapes.small)
                ShapeChip("medium", MaterialTheme.shapes.medium)
                ShapeChip("large", MaterialTheme.shapes.large)
                ShapeChip("extraLarge", MaterialTheme.shapes.extraLarge)
            }
        }

        Section("间距") {
            SpacingBar("sm", spacing.sm)
            SpacingBar("md", spacing.md)
            SpacingBar("lg", spacing.lg)
            SpacingBar("xl", spacing.xl)
            Text(
                text = "screenEdge = ${spacing.screenEdge.value.toInt()}dp",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(BrickTheme.spacing.sm)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun Swatch(label: String, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BrickTheme.spacing.xxs),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(color, MaterialTheme.shapes.small),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeRow(name: String, style: TextStyle) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BrickTheme.spacing.xxs),
    ) {
        Text(
            text = "$name · ${style.fontSize.value.toInt()}sp",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = "订单详情 Brick", style = style)
    }
}

@Composable
private fun ShapeChip(label: String, shape: androidx.compose.ui.graphics.Shape) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun SpacingBar(label: String, width: Dp) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BrickTheme.spacing.sm),
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(12.dp)
                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall),
        )
        Text(
            text = "$label = ${width.value.toInt()}dp",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
