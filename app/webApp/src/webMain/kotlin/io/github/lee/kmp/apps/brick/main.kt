package io.github.lee.kmp.apps.brick

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.github.lee.kmp.apps.brick.di.startBrickKoin

/** Web 宿主（js / wasmJs 共用）：同桌面，先起容器再挂 UI。 */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    startBrickKoin()
    ComposeViewport {
        App()
    }
}
