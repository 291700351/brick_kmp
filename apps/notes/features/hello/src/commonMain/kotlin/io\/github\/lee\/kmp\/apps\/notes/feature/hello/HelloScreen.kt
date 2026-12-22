package io.github.lee.kmp.apps.notes.feature.hello

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 页面只收**回调**，不认识 NavController、也不认识 AppNavigator。
 * 这样它在 `@Preview`、截图测试、storybook 里都能单独跑。
 */
@Composable
fun HelloScreen(onOpenDetail: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("你好，notes", style = MaterialTheme.typography.headlineSmall)
        Text(
            "这是最小可跑的空 feature：改它、或复制它，就是你的第一个业务页面。",
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onOpenDetail) {
            Text("打开详情页")
        }
    }
}

@Composable
fun HelloDetailScreen(id: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("详情：$id", style = MaterialTheme.typography.headlineSmall)
        Button(onClick = onBack) {
            Text("返回")
        }
    }
}
