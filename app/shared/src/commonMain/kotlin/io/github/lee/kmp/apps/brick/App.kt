package io.github.lee.kmp.apps.brick

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.lee.brick.kmp.session.Session
import io.github.lee.brick.kmp.session.SessionState
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import io.github.lee.kmp.apps.brick.auth.LoginScreen
import io.github.lee.kmp.apps.brick.demo.demoGraph
import io.github.lee.kmp.apps.brick.navigation.AppNavHost
import io.github.lee.kmp.apps.brick.navigation.AppRoutes
import io.github.lee.kmp.apps.brick.navigation.NavControllerNavigator
import io.github.lee.kmp.apps.brick.ui.HomeScreen
import org.koin.compose.KoinContext
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/**
 * 四个宿主（android / desktop / web / ios）的唯一入口。
 *
 * 宿主只管"容器"：Android `setContent { App() }`、桌面 `Window { App() }`、
 * Web `ComposeViewport { App() }`、iOS `ComposeUIViewController { App() }`。
 *
 * **容器不在这里启动**：各宿主入口调 `startBrickKoin()`（Android 在 `Application.onCreate`），
 * 这里只把已有的容器接进组合树（[KoinContext]），不负责 start / close。
 *
 * 为什么不让 `App()` 自己 start：
 * 1. Android 上 `Application.onCreate` 才是进程级时机，放 `setContent` 会被 Activity 重建反复 close/open，
 *    单例（HttpClient 的连接池）跟着一起重开；
 * 2. 非 UI 的入口（WorkManager、通知、ContentProvider）拿不到组合树，容器必须比 UI 活得更久；
 * 3. 预览/测试可以直接套一个自己的容器，不必改 `App()`。
 */
@Composable
fun App() {
    // getKoin() 取组合树里最近的容器：宿主 startKoin 的那个，或 @Preview 里临时套的那个
    val koin = getKoin()
    KoinContext(koin) {
        // 非 Android 平台没有谁自动提供 ViewModelStoreOwner（Android 的是 ComponentActivity 给的）。
        // 主界面里的页面都活在 NavHost 里，每层 entry 自带一个；但**登录页在 NavHost 之外**，
        // 它的 `koinViewModel()` 会因为没有 owner 直接抛 "No ViewModelStoreOwner was provided"。
        // 只在缺失时补一个，Android 上仍然用 Activity 的那个（不然会丢掉 SavedStateHandle 的恢复能力）。
        val existing = LocalViewModelStoreOwner.current
        if (existing != null) {
            AppRoot()
        } else {
            val owner = remember { AppViewModelStoreOwner() }
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { AppRoot() }
        }
    }
}

/** 只为"NavHost 之外的页面"兜底的容器；跟着 `App()` 的组合存活，不跨进程。 */
private class AppViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
}

/**
 * 应用装配根：**登录态决定整棵树** → 主题 → 全局 Scaffold → NavHost。
 *
 * ## 为什么登录页不是 NavHost 里的一条路由
 *
 * 登录态是"整棵树要不要存在"的开关，不是栈里的一层。做成路由就必须处理两件事：
 * 登录成功清一次栈（否则返回键能回到登录页）、退出登录再清一次（否则主界面留在栈里）；
 * 每加一个入口都得记得清。按 [SessionState] 分支渲染后，这个问题根本不存在——
 * 未登录时主界面**没有实例**，栈天然是空的，ViewModel 也跟着一起销毁。
 *
 * ## 为什么必须有 `Unknown` 这一档
 *
 * 进程起来时 secrets 还没读完。没有 `Unknown` 的话首帧会先画登录页、读完再跳主界面，
 * 用户看到的是"闪一下"。所以 `Unknown` 只显示一个转圈，读完才决定画哪棵树。
 */
@Composable
internal fun AppRoot() {
    BrickTheme {
        val session = koinInject<Session>()
        val state by session.state.collectAsState()

        // 启动读一次本地登录态。restore() 幂等：重组 / Activity 重建重复调也不会反复读 Keystore
        LaunchedEffect(session) { session.restore() }

        when (state) {
            SessionState.Unknown -> BootScreen()
            SessionState.LoggedOut -> LoginScreen()
            is SessionState.LoggedIn -> MainScaffold()
        }
    }
}

/** 首帧占位：只等 secrets 读完，通常几毫秒（Android 上要过一次 Keystore）。 */
@Composable
private fun BootScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/**
 * 已登录后的主壳：全局 Scaffold → NavHost，从外到内只有这两层。
 *
 * 1. `Scaffold` 只放**全局恒定**项（snackbarHost / bottomBar / insets）。
 *    页面自己的 topBar 由页面内的 `Scaffold(contentWindowInsets = WindowInsets(0))` 负责——
 *    每页标题/返回/搜索框都不一样，按 route 查表迟早撑破；
 * 2. `padding` 只在 [AppNavHost] 上消费一次，页面里不要再加 `safePadding`。
 *
 * 接一个 feature = 一行：feature 自己导出 `NavGraphBuilder` 扩展，app 只把它挂进来。
 */
@Composable
private fun MainScaffold() {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    // AppNavigator 的实现只在这建一次，往下传；feature 只认接口，不认 NavController
    val navigator = remember(nav) { NavControllerNavigator(nav) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        AppNavHost(
            startDestination = AppRoutes.HOME,
            navController = nav,
            modifier = Modifier.padding(padding),
        ) {
            // 占位首页（设计系统自检 + 会话面板），真首页落地时换成 xxxScreen(...)
            composable(AppRoutes.HOME) {
                HomeScreen(onOpenDemo = { nav.navigate(AppRoutes.DEMO) })
            }

            // 各 feature 在这挂一行。demo 模块的列表页 + 详情页由它自己注册
            demoGraph(navigator = navigator)
        }
    }
}
