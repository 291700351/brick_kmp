package io.github.lee.kmp.apps.brick.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.image.BrickImage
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
            DemoRow(item = item, onClick = { onOpenDetail(item.id) })
        }
    }
}

/**
 * 一行：封面 + 标题 + id。
 *
 * 封面**故意不给 `loading` / `error` 槽位**：不传槽位时 [BrickImage] 走普通 `AsyncImage`，
 * 不会为每张图开一层 subcomposition——列表里滚动时这个差别很实在。占位改用
 * `Modifier.background(...)`（纯色底，不进组合树），图还没到就是一块色块。
 *
 * `coverUrl` 是 `DemoBackend` 里现拼的 PNG，请求走的也是**同一个** HttpClient（MockEngine），
 * 所以这一屏同时验证了"图片与接口共用引擎"和磁盘缓存：第二页回来时 URL 相同，直接命中缓存。
 */
@Composable
private fun DemoRow(item: DemoItem, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = BrickTheme.spacing.screenEdge,
                vertical = BrickTheme.spacing.listItemVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrickImage(
            model = item.coverUrl,
            contentDescription = item.title,
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, shape),
            clip = shape,
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = item.title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "id=${item.id}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
