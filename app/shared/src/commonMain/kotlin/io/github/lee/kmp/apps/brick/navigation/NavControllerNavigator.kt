package io.github.lee.kmp.apps.brick.navigation

import androidx.navigation.NavHostController

/**
 * [AppNavigator] 在 app 层的唯一实现：语义化方法 → NavController 调用。
 *
 * 栈控制（`launchSingleTop`、`popUpTo`、`saveState`）全写在这里，
 * 业务代码只写 `navigator.openOrderDetail(id)`，不需要记这些参数。
 */
class NavControllerNavigator(
    private val nav: NavHostController,
) : AppNavigator {

    override fun back() {
        // 栈底返回 popBackStack 会返回 false；桌面/Web 上不做事，Android 由系统返回键兜底
        nav.popBackStack()
    }

    //== 实现新增方法时按这个格式，栈参数在这里一次性决定 ==========================
    //
    // override fun openOrderDetail(orderId: String) {
    //     nav.navigate(AppRoutes.orderDetail(orderId)) {
    //         launchSingleTop = true    // 连点两次不会叠两层同样的页面
    //     }
    // }
}
