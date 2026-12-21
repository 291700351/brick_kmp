package io.github.lee.kmp.apps.brick

import androidx.compose.ui.window.ComposeUIViewController
import io.github.lee.kmp.apps.brick.di.startBrickKoin
import platform.UIKit.UIViewController

/**
 * iOS 宿主入口。容器在这里起：Swift 侧 `ComposeView` 一创建就调它，
 * 早于任何 Compose 组合。
 *
 * `startBrickKoin()` 是幂等的——Xcode 预览 / 多次创建 controller 不会因为重复 startKoin 崩掉。
 */
fun MainViewController(): UIViewController {
    startBrickKoin()
    return ComposeUIViewController { App() }
}
