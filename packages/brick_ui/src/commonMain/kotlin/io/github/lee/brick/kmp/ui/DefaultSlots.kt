package io.github.lee.brick.kmp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ErrorCode

/** 默认加载态：居中转圈。要骨架屏就在调用处传自己的 `loading` slot。 */
@Composable
fun DefaultLoading(
    modifier: Modifier = Modifier,
    tip: String? = null,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
            if (tip != null) {
                Text(tip, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** 默认空态。文案按业务传，别在基础库里写死"暂无数据"这种含糊说法以外的内容。 */
@Composable
fun DefaultEmpty(
    modifier: Modifier = Modifier,
    text: String = "暂无数据",
) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 默认错误态。
 *
 * 文案优先用 `AppException.msg`（后端给的提示语），没有就按 [ErrorCode] 兜一句。
 * 401 这类需要"重新登录"而不是"重试"的场景，调用处通过 `failure` slot 自己定制，
 * 基础库不猜业务。
 */
@Composable
fun DefaultFailure(
    error: AppException,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "重试",
) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = error.msg.ifBlank { fallbackMessage(error) },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onRetry) { Text(actionLabel) }
        }
    }
}

private fun fallbackMessage(error: AppException): String = when (error.code) {
    ErrorCode.NETWORK -> "网络连接异常"
    ErrorCode.TIMEOUT -> "请求超时"
    ErrorCode.EMPTY_BODY -> "服务没有返回内容"
    ErrorCode.SERIALIZATION -> "数据解析失败"
    else -> "加载失败 (code=${error.code})"
}
