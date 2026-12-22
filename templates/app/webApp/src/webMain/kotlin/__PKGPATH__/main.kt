package __APP_ID__

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.bindToBrowserNavigation
import __APP_ID__.di.startBrickKoin

/**
 * Web 宿主（js / wasmJs 共用）：同桌面，先起容器再挂 UI。
 *
 * `bindToBrowserNavigation()` 必须在这调：它把浏览器的**前进/后退**和地址栏接到 NavHost 的返回栈上
 * （URL 用 `#<route>` 表示当前页面）。不绑的话 NavHost 只是内存里一份栈，浏览器的返回键要么
 * 什么都不做、要么直接把用户带离站点——表现就是"web 上回不去"。
 *
 * 这是 Compose Multiplatform 官方在 web 上对接历史的入口，别自己监听 popstate 再 `navigateUp()`：
 * 那样地址栏、前进键、深链会对不上，栈迟早歪掉。
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalBrowserHistoryApi::class)
fun main() {
    startBrickKoin()
    ComposeViewport {
        App(
            onNavHostReady = { navController -> navController.bindToBrowserNavigation() },
        )
    }
}
