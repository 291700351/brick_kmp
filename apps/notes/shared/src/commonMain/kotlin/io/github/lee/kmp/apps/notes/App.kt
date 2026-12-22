package io.github.lee.kmp.apps.notes

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import io.github.lee.kmp.apps.notes.core.AppRoutes
import io.github.lee.kmp.apps.notes.feature.hello.helloGraph
import io.github.lee.kmp.apps.notes.navigation.AppNavHost
import io.github.lee.kmp.apps.notes.navigation.NavControllerNavigator

/**
 * 四个宿主的**唯一入口**。宿主只管外层容器：
 * Android `setContent { App() }`、桌面 `Window { App() }`、
 * Web `ComposeViewport { App() }`、iOS `ComposeUIViewController { App() }`。
 *
 * 容器不在这里启动：各宿主入口调 `startBrickKoin()`（Android 在 `Application.onCreate`）。
 * 放这里会被 Activity 重建反复 start/close，单例（HttpClient 连接池）跟着一起重开。
 */
@Composable
fun App() {
    BrickTheme {
        MainScaffold()
    }
}

/**
 * 主壳：全局 Scaffold → NavHost，从外到内只有这两层。
 *
 * - `Scaffold` 只放**全局恒定**项（snackbarHost / bottomBar / insets）；
 *   页面自己的 topBar 由页面内的 Scaffold 负责，按 route 查表迟早撑破；
 * - `padding` 只在这里消费一次，页面里不要再加。
 *
 * 接一个 feature = 一行：feature 自己导出 `NavGraphBuilder` 扩展，这里只把它挂进来。
 */
@Composable
private fun MainScaffold() {
    val nav = rememberNavController()
    // AppNavigator 的实现只建一次，往下传；feature 只认接口，不认 NavController
    val navigator = remember(nav) { NavControllerNavigator(nav) }

    Scaffold { padding ->
        AppNavHost(
            startDestination = AppRoutes.HELLO,
            navController = nav,
            modifier = Modifier.padding(padding),
        ) {
            helloGraph(navigator = navigator)
        }
    }
}
