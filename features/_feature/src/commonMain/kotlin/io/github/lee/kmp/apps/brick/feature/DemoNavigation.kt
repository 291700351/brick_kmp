package io.github.lee.kmp.apps.brick.feature

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.lee.kmp.apps.brick.navigation.AppNavigator
import io.github.lee.kmp.apps.brick.navigation.AppRoutes

/**
 * feature 对外的唯一入口：一个 [NavGraphBuilder] 扩展。
 *
 * app 那边只写一行：
 * ```
 * demoScreen(createViewModel = graph::demoViewModel, navigator = navigator)
 * ```
 * 路由、VM 创建、页面装配都在 feature 内部；app 不认识 `DemoRepository` / `DemoApi`。
 *
 * 跨 feature 跳转就在这里把 [AppNavigator] 的方法引用透给页面——
 * **页面本身只收 `() -> Unit` 回调**，不 import 任何导航类型，这样能单独 preview。
 *
 * @param createViewModel 由 app 的 AppGraph 提供（HttpClient、baseUrl 都在那边）
 * @param navigator app 层实现，见 `NavControllerNavigator`
 * @param route 默认取 [AppRoutes] 里的常量；测试时可以覆盖
 */
fun NavGraphBuilder.demoScreen(
    createViewModel: () -> DemoViewModel,
    navigator: AppNavigator,
    route: String = AppRoutes.DEMO,
) {
    composable(route) {
        val vm: DemoViewModel = viewModel { createViewModel() }
        DemoScreen(
            vm = vm,
            onBack = navigator::back,
            // 跨 feature 就这一行，例如：
            // onOpenOrderDetail = navigator::openOrderDetail,
        )
    }
}
