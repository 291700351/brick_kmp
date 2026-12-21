package io.github.lee.kmp.apps.brick

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.github.lee.kmp.apps.brick.di.startBrickKoin

/**
 * 桌面宿主：容器必须在**第一次组合之前**起来，因为 `App()` 里只做 `KoinContext`（借用已有容器），
 * 不会自己 startKoin。
 */
fun main() {
    startBrickKoin()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "BrickKMP",
        ) {
            App()
        }
    }
}
