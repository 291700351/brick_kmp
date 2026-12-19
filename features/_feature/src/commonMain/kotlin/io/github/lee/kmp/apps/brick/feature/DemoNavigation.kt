package io.github.lee.kmp.apps.brick.feature

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

/** 路由常量。约定 `feature/xxx`，避免和别的 feature 撞。 */
const val DEMO_ROUTE: String = "feature/demo"

/**
 * feature 对外的唯一入口：一个 [NavGraphBuilder] 扩展。
 *
 * app 那边只写一行 `demoScreen(createViewModel = graph::demoViewModel, onBack = navController::popBackStack)`，
 * 路由、VM 创建、页面装配全在 feature 内部，app 不认识 `DemoRepository` / `DemoApi`。
 *
 * @param createViewModel 由 app 的 AppGraph 提供（HttpClient、baseUrl 都在那边），
 *   feature 不自己 new HttpClient，也不读环境变量。
 */
fun NavGraphBuilder.demoScreen(
    createViewModel: () -> DemoViewModel,
    onBack: () -> Unit,
    route: String = DEMO_ROUTE,
) {
    composable(route) {
        val vm: DemoViewModel = viewModel { createViewModel() }
        DemoScreen(vm = vm, onBack = onBack)
    }
}
