package io.github.lee.kmp.apps.brick

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.lee.kmp.apps.brick.demo.demoGraph

import io.github.lee.kmp.apps.brick.navigation.AppNavHost
import io.github.lee.kmp.apps.brick.navigation.AppRoutes
import io.github.lee.kmp.apps.brick.navigation.NavControllerNavigator
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import org.koin.compose.KoinContext
import org.koin.compose.getKoin
import io.github.lee.kmp.apps.brick.ui.HomeScreen

/**
 * 四个宿主（android / desktop / web / ios）的唯一入口。
 *
 * 宿主只管"容器"：Android `setContent { App() }`、桌面 `Window { App() }`、
 * Web `ComposeViewport { App() }`、iOS `ComposeUIViewController { App() }`。
 *
 * **容器不在这里启动**：各宿主入口调 `startBrickKoin()`（Android 在 `Application.onCreate`），
 * 这里只把已有的容器接进组合树（[KoinContext]），不负责 start / close。
 *
 * 为什么不让 `App()` 自己 start：
 * 1. Android 上 `Application.onCreate` 才是进程级时机，放 `setContent` 会被 Activity 重建反复 close/open，
 *    单例（HttpClient 的连接池）跟着一起重开；
 * 2. 非 UI 的入口（WorkManager、通知、ContentProvider）拿不到组合树，容器必须比 UI 活得更久；
 * 3. 预览/测试可以直接套一个自己的容器，不必改 `App()`。
 */
@Composable
fun App() {
    // getKoin() 取组合树里最近的容器：宿主 startKoin 的那个，或 @Preview 里临时套的那个
    val koin = getKoin()
    KoinContext(koin) { AppRoot() }
}

/**
 * 应用装配根：主题 → 全局 Scaffold → NavHost，从外到内只有这三层。
 *
 * 1. [BrickTheme] 最外层——`Scaffold` 的容器色、`SnackbarHost` 配色都从 `MaterialTheme` 取；
 * 2. `Scaffold` 只放**全局恒定**项（snackbarHost / bottomBar / insets）。
 *    页面自己的 topBar 由页面内的 `Scaffold(contentWindowInsets = WindowInsets(0))` 负责——
 *    每页标题/返回/搜索框都不一样，按 route 查表迟早撑破；
 * 3. `padding` 只在 [AppNavHost] 上消费一次，页面里不要再加 `safePadding`。
 *
 * 接一个 feature = 一行：feature 自己导出 `NavGraphBuilder` 扩展，app 只把它挂进来。
 */
@Composable
internal fun AppRoot() {
    BrickTheme {
        val nav = rememberNavController()
        val snackbar = remember { SnackbarHostState() }
        // AppNavigator 的实现只在这建一次，往下传；feature 只认接口，不认 NavController
        val navigator = remember(nav) { NavControllerNavigator(nav) }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            AppNavHost(
                startDestination = AppRoutes.HOME,
                navController = nav,
                modifier = Modifier.padding(padding),
            ) {
                // 占位首页（设计系统自检），真首页落地时换成 xxxScreen(...)
                composable(AppRoutes.HOME) {
                    HomeScreen(onOpenDemo = { nav.navigate(AppRoutes.DEMO) })
                }

                // 各 feature 在这挂一行。demo 模块的列表页 + 详情页由它自己注册
                demoGraph(navigator = navigator)
            }
        }
    }
}
