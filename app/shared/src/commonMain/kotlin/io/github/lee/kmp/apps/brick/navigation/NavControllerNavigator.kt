package io.github.lee.kmp.apps.brick.navigation

import androidx.navigation.NavHostController

/**
 * [AppNavigator] 在 app 层的唯一实现：语义化方法 → NavController 调用。
 *
 * 栈控制（`launchSingleTop`、`popUpTo`、`saveState`）全写在这里，
 * 业务代码只写 `navigator.openDemoDetail(id)`，不需要记这些参数。
 */
class NavControllerNavigator(
    private val nav: NavHostController,
) : AppNavigator {

    override fun back() {
        nav.popBackStack()
    }

    override fun openDemoDetail(demoId: String) {
        nav.navigate(AppRoutes.demoDetail(demoId)) {
            launchSingleTop = true // 连点两次不会叠两层同样的页面
        }
    }
}
