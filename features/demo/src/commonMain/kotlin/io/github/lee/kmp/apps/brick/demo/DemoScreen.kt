package io.github.lee.kmp.apps.brick.demo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.page.PagingPage
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * 演示列表页：四态 + 提示条 + 下拉刷新 + 触底加载，一行 [PagingPage] 全接好。
 *
 * 顶栏归页面自己（`contentWindowInsets = WindowInsets(0)` + `TopAppBar(windowInsets = WindowInsets(0))`）；
 * 全局 `Scaffold` 留在 `AppRoot`，那里只放 snackbarHost / bottomBar / insets。
 *
 * 页面只收回调：`onBack`、`onOpenDetail`。**不认识 NavController，也不认识 AppNavigator**，
 * 所以 @Preview 和 sandbox 里都能单独跑。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScreen(
    modifier: Modifier = Modifier,
    // 默认从容器取：DemoViewModel 在 demoModule 里登记，依赖由 Koin 自动接
    vm: DemoViewModel = koinViewModel(),
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {


    // 首载只触发一次；load() 内部会取消上一个 Job
    LaunchedEffect(vm) { vm.load() }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("演示列表") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                windowInsets = WindowInsets(0),
            )
        },
    ) { inner ->
        PagingPage(
            vm = vm,
            modifier = Modifier.fillMaxSize().padding(inner),
            key = { it.id },
        ) { item ->
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDetail(item.id) }
                    .padding(
                        horizontal = BrickTheme.spacing.screenEdge,
                        vertical = BrickTheme.spacing.listItemVertical,
                    ),
            )
        }
    }
}
