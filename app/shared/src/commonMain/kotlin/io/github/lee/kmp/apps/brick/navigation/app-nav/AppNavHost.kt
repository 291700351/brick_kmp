package io.github.lee.kmp.apps.brick.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController

/**
 * 唯一的 NavHost：把每个 feature 导出的 `NavGraphBuilder` 扩展拼起来。
 *
 * 四个宿主（android / desktop / web / ios）共用这一个函数，各自只负责外层容器。
 * feature 内部不认识它——feature 只导出 `fun NavGraphBuilder.xxxScreen(...)`。
 *
 * ```kotlin
 * val nav = rememberNavController()
 * val navigator = remember(nav) { NavControllerNavigator(nav) }
 *
 * AppNavHost(
 *     startDestination = AppRoutes.DEMO,
 *     navController = nav,
 *     modifier = Modifier.padding(padding),   // 外层 Scaffold 的 insets 只在这里消费一次
 * ) {
 *     demoScreen(createViewModel = graph::demoViewModel, navigator = navigator)
 *     // orderScreen(createViewModel = graph::orderViewModel, navigator = navigator)
 * }
 * ```
 *
 * @param builder 各 feature 的注册块。`this` 是 [NavGraphBuilder]，所以直接写
 *   `demoScreen(...)` 就是 `NavGraphBuilder.demoScreen(...)`。
 */
@Composable
fun AppNavHost(
    startDestination: String,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    builder: NavGraphBuilder.() -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
    ) {
        builder()
    }
}
