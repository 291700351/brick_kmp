package io.github.lee.kmp.apps.notes.navigation

import androidx.navigation.NavHostController
import io.github.lee.kmp.apps.notes.core.AppNavigator
import io.github.lee.kmp.apps.notes.core.AppRoutes

/**
 * [AppNavigator] 在 app 层的唯一实现：语义化方法 → NavController 调用。
 *
 * 栈控制（`launchSingleTop`、`popUpTo`、`saveState`）全写在这里，
 * 业务代码只写 `navigator.openHelloDetail(id)`，不用记这些参数。
 */
class NavControllerNavigator(
    private val nav: NavHostController,
) : AppNavigator {

    override fun back() {
        nav.popBackStack()
    }

    override fun openHelloDetail(id: String) {
        nav.navigate(AppRoutes.helloDetail(id)) {
            // 连点两次不会叠出两层同样的页面
            launchSingleTop = true
        }
    }
}
