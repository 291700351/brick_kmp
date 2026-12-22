package io.github.lee.kmp.apps.notes.feature.hello

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.savedstate.read
import io.github.lee.kmp.apps.notes.core.AppNavigator
import io.github.lee.kmp.apps.notes.core.AppRoutes

/**
 * feature 对外的**唯一入口**：一个 `NavGraphBuilder` 扩展。
 *
 * app 层只写一行 `helloGraph(navigator)` 就完成注册，不需要知道这里有几个页面、
 * 每个页面吃什么参数。加页面只改这个文件。
 */
fun NavGraphBuilder.helloGraph(navigator: AppNavigator) {
    composable(AppRoutes.HELLO) {
        // 页面只收回调：它不认识 NavController，也不认识 AppNavigator
        HelloScreen(onOpenDetail = { navigator.openHelloDetail("1") })
    }

    composable(AppRoutes.HELLO_DETAIL) { entry ->
        // 路径参数在**这里**解析，key 用 core 里的常量；
        // navigation 2.10 起 arguments 是 SavedState，读值要套 read { }
        val id = entry.arguments?.read { getString(AppRoutes.ARG_HELLO_ID) }.orEmpty()
        HelloDetailScreen(id = id, onBack = navigator::back)
    }
}
