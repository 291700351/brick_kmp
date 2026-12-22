package aa.com

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import aa.com.di.startBrickKoin

/**
 * 桌面宿主：容器必须在**第一次组合之前**起来——`App()` 只借用已有容器，不会自己 startKoin。
 */
fun main() {
    startBrickKoin()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "a",
        ) {
            App()
        }
    }
}
