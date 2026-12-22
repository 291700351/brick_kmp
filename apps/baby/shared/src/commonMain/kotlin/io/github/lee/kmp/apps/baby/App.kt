package io.github.lee.kmp.apps.baby

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import io.github.lee.kmp.apps.baby.core.AppRoutes
import io.github.lee.kmp.apps.baby.feature.track.trackGraph
import io.github.lee.kmp.apps.baby.navigation.AppNavHost
import io.github.lee.kmp.apps.baby.navigation.NavControllerNavigator
import org.koin.compose.viewmodel.koinViewModel
import io.github.lee.kmp.apps.baby.feature.track.ui.TimelineViewModel

/**
 * 三个宿主的唯一入口（Android / 桌面 / iOS）。
 *
 * 容器不在这里启动：宿主入口调 `startBrickKoin()`（Android 在 `Application.onCreate`）。
 */
@Composable
fun App() {
    BrickTheme {
        MainShell()
    }
}

/**
 * 主壳只有 Scaffold → NavHost 两层：
 * - Scaffold 放全局恒定项（v1 还没有 bottomBar / snackbar）；
 * - padding 只在这里消费一次，页面里不要再加。
 */
@Composable
private fun MainShell() {
    val nav = rememberNavController()
    val navigator = remember(nav) { NavControllerNavigator(nav) }

    Scaffold { padding ->
        AppNavHost(
            startDestination = AppRoutes.TIMELINE,
            navController = nav,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // 接一个 feature = 一行
            trackGraph(viewModel = { koinViewModel<TimelineViewModel>() })
        }
    }
}
