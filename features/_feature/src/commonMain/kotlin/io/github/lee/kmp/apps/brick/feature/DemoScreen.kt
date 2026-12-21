package io.github.lee.kmp.apps.brick.feature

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.page.PagingPage
import org.koin.compose.viewmodel.koinViewModel

/**
 * 页面：四态 + 提示条 + 下拉刷新 + 触底加载，一行 [PagingPage] 全接好。
 *
 * 顶栏归页面自己（`contentWindowInsets = WindowInsets(0)` + `TopAppBar(windowInsets = WindowInsets(0))`），
 * 因为每页 topBar 都不一样；`Scaffold` 本身留在 `AppRoot` 那一层，只放全局恒定项
 * （snackbarHost / bottomBar / insets），不在这里重复包一层。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScreen(
    // 默认从容器取（demoModule 里 viewModelOf(::DemoViewModel) 登记过）
    vm: DemoViewModel = koinViewModel(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 首载只触发一次；load() 内部会取消上一个 Job，安全
    LaunchedEffect(vm) { vm.load() }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("示例功能") },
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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
