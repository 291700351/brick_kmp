package io.github.lee.kmp.apps.brick.feature

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.lee.kmp.apps.brick.navigation.AppNavigator
import io.github.lee.kmp.apps.brick.navigation.AppRoutes

/**
 * feature 对外的唯一入口：一个 [NavGraphBuilder] 扩展。
 *
 * app 那边只写一行：
 * ```
 * demoScreen(navigator = navigator)
 * ```
 * 路由、VM 装配、页面组装都在 feature 内部；app 不认识 `DemoRepository` / `DemoApi`。
 *
 * VM 由容器给：[demoModule] 的 `viewModelOf(::DemoViewModel)` + 页面默认参数 `koinViewModel()`，
 * 所以这里连"VM 从哪来"都不用管。
 *
 * 跨 feature 跳转就把 [AppNavigator] 的方法引用透给页面——
 * **页面本身只收 `() -> Unit` 回调**，不 import 任何导航类型，这样能单独 preview。
 *
 * @param navigator app 层实现，见 `NavControllerNavigator`
 * @param route 默认取 [AppRoutes] 里的常量；测试时可以覆盖
 */
fun NavGraphBuilder.demoScreen(
    navigator: AppNavigator,
    route: String = AppRoutes.DEMO,
) {
    composable(route) {
        DemoScreen(
            onBack = navigator::back,
            // 跨 feature 就这一行，例如：
            // onOpenOrderDetail = navigator::openOrderDetail,
        )
    }
}
