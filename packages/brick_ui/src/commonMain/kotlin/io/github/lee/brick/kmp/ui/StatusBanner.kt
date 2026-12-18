package io.github.lee.brick.kmp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.foundation.AppException

/**
 * 顶部提示条：表达"有数据，但这次刷新失败了"（对应 `Success.warning`）。
 *
 * 用常驻 inline bar 而不是 Snackbar——"刷新失败"在用户重新操作之前一直是有效的状态，
 * 不是瞬时事件；Snackbar 几秒后自动消失，用户很容易根本没看到。
 *
 * 实现细节：[warning] 变成 null 时退出动画期间内容不能变成空串，
 * 所以用 [lastShown] 兜住最后一次非空值，否则提示条会先"文字消失"再"高度收起"，闪一下。
 *
 * @param warning 为空时提示条隐藏。
 * @param onDismiss 关闭回调，通常把 state 里的 warning 清掉（重新 fetch 或本地忽略）。
 * @param onAction 可选的操作按钮，比如"重试"，不传则不显示。
 */
@Composable
fun StatusBanner(
    warning: AppException?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "重试",
    onAction: (() -> Unit)? = null,
) {
    var lastShown by remember { mutableStateOf<AppException?>(null) }
    if (warning != null) lastShown = warning

    AnimatedVisibility(
        visible = warning != null,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = lastShown?.msg.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (onAction != null) {
                    TextButton(onClick = onAction) { Text(actionLabel) }
                }
                IconButton(onClick = onDismiss) {
                    Text("×", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
