package io.github.lee.kmp.apps.baby.navigation

import androidx.navigation.NavHostController
import io.github.lee.kmp.apps.baby.core.AppNavigator

/** [AppNavigator] 在 app 层的唯一实现：语义化方法 → NavController 调用，栈控制参数全在这里。 */
class NavControllerNavigator(
    private val nav: NavHostController,
) : AppNavigator {

    override fun back() {
        // 栈底时 popBackStack 返回 false，Android 交给系统返回键兜底，不在这里抛
        nav.popBackStack()
    }
}
