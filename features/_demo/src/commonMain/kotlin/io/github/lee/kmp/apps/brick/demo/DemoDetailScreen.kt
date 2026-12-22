package io.github.lee.kmp.apps.brick.demo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.lee.brick.kmp.ui.theme.BrickTheme

/**
 * 演示详情页：证明"路由参数真的传过来了"。
 *
 * 参数从 `NavBackStackEntry.arguments` 里取，**key 用 `AppRoutes.ARG_*` 常量**，
 * 取参数这一步在 `DemoNavigation.kt` 的 composable 里做，页面只收一个普通 `String`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoDetailScreen(
    demoId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = BrickTheme.spacing

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("演示详情") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                windowInsets = WindowInsets(0),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner).padding(spacing.screenEdge),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text("从列表点进来时带的参数", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("demoId = $demoId", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "这个页面没有自己的网络请求，只验证「跳转传参 + 返回栈」这一条链路。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
