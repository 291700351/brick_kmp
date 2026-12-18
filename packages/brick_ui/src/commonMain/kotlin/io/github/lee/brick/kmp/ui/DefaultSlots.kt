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
 * 默认错误态。入参是**已成文的提示语**，不是异常对象。
 *
 * 为什么只收 String：按 `code` 猜话术是业务判断（-401 该"去登录"还是"重试"），
 * 放在组件库里会让错误分支漏进 view 代码。文案由调用方（通常是 VM）给全，
 * 这里只兜一个空串保底。
 */
@Composable
fun DefaultFailure(
    message: String,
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
                text = message.ifBlank { "加载失败" },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onRetry) { Text(actionLabel) }
        }
    }
}
