package io.github.lee.kmp.apps.brick.demo

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.savedstate.read
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.lee.kmp.apps.brick.navigation.AppNavigator
import io.github.lee.kmp.apps.brick.navigation.AppRoutes

/**
 * feature 对外的唯一入口：**一个函数注册整张子图**。
 *
 * app 那边只写一行：
 * ```
 * demoGraph(createViewModel = graph::demoViewModel, navigator = navigator)
 * ```
 * 列表页、详情页、路由、参数解析全在模块内部；app 不认识 `DemoRepository` / `DemoApi`。
 *
 * 跨页面跳转只在这里把 [AppNavigator] 的方法引用透给页面——
 * 页面本身只收 `() -> Unit` / `(String) -> Unit` 回调，不 import 任何导航类型。
 *
 * @param createViewModel 由 app 的 AppGraph 提供（HttpClient、baseUrl 在那边）
 * @param navigator app 层实现，见 `NavControllerNavigator`
 */
fun NavGraphBuilder.demoGraph(
    createViewModel: () -> DemoViewModel,
    navigator: AppNavigator,
) {
    composable(AppRoutes.DEMO) {
        val vm: DemoViewModel = viewModel { createViewModel() }
        DemoScreen(
//            vm = vm,
            onBack = navigator::back,
            onOpenDetail = navigator::openDemoDetail,
        )
    }

    composable(AppRoutes.DEMO_DETAIL) { entry ->
        // 路径参数在这里解析，key 用常量；页面只收普通 String
        val demoId = entry.arguments?.read { getString(AppRoutes.ARG_DEMO_ID) }.orEmpty()
        DemoDetailScreen(demoId = demoId, onBack = navigator::back)
    }
}
