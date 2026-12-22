package io.github.lee.kmp.apps.baby.feature.track

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.lee.kmp.apps.baby.core.AppRoutes
import io.github.lee.kmp.apps.baby.feature.track.ui.TimelineScreen
import io.github.lee.kmp.apps.baby.feature.track.ui.TimelineViewModel

/**
 * feature 自己导出导航图，app 只负责把 `trackGraph(...)` 挂进 NavHost 一行。
 *
 * ViewModel 由调用方注入（app 层用 `koinViewModel()`，`@Preview` 里可以塞一个假的），
 * 所以这个文件不需要认识 Koin。
 */
fun NavGraphBuilder.trackGraph(viewModel: @Composable () -> TimelineViewModel) {
    composable(AppRoutes.TIMELINE) {
        val vm = viewModel()
        val state by vm.state.collectAsState()
        TimelineScreen(
            state = state,
            onFeedBreast = vm::feedBreast,
            onFeedBottle = vm::feedBottle,
            onDiaper = vm::diaper,
            onStartSleep = vm::startSleep,
            onEndSleep = vm::endSleep,
        )
    }
}
