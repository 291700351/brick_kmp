package io.github.lee.kmp.apps.brick

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "BrickKMP",
    ) {
        App()
    }
}
