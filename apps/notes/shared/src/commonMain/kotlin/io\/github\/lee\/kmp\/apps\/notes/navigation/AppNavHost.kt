package io.github.lee.kmp.apps.notes.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController

/**
 * 唯一的 NavHost：把每个 feature 导出的 `NavGraphBuilder` 扩展拼起来。
 *
 * 四个宿主共用这一个函数，各自只负责外层容器；feature 内部完全不认识它。
 *
 * @param builder 各 feature 的注册块。`this` 是 [NavGraphBuilder]，所以直接写
 *   `helloGraph(navigator)` 就是 `NavGraphBuilder.helloGraph(navigator)`。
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
