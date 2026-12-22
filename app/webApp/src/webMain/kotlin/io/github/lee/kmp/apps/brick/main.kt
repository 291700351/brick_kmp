package io.github.lee.kmp.apps.brick

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.bindToBrowserNavigation
import io.github.lee.kmp.apps.brick.di.startBrickKoin

/**
 * Web 宿主（js / wasmJs 共用）：同桌面，先起容器再挂 UI。
 *
 * `bindToBrowserNavigation()` 必须在这调：它把浏览器的**前进/后退**和地址栏接到 NavHost 的返回栈上
 * （URL 用 `#<route>` 表示当前页面）。不绑的话 NavHost 只是一份内存里的栈，浏览器返回键要么
 * 无效、要么直接把用户带离页面——这就是"web 上回不去"的原因。
 *
 * 这是 Compose Multiplatform 官方在 web 上对接历史的唯一入口，别自己监听 popstate 再
 * `navigateUp()`：那样只会影子栈越来越歪（地址栏、前进键、深链全都对不上）。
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
