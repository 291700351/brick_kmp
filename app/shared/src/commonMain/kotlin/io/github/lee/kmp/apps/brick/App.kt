package io.github.lee.kmp.apps.brick

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.lee.brick.kmp.image.BrickImageConfig
import io.github.lee.brick.kmp.image.BrickImageProvider
import io.github.lee.brick.kmp.session.Session
import io.github.lee.brick.kmp.session.SessionState
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import io.github.lee.kmp.apps.brick.auth.LoginScreen
import io.github.lee.kmp.apps.brick.demo.demoGraph
import io.github.lee.kmp.apps.brick.navigation.AppNavHost
import io.github.lee.kmp.apps.brick.navigation.AppRoutes
import io.github.lee.kmp.apps.brick.navigation.NavControllerNavigator
import io.github.lee.kmp.apps.brick.ui.HomeScreen
import io.ktor.client.HttpClient
import org.koin.compose.koinInject

/**
 * 四个宿主（android / desktop / web / ios）的唯一入口。
 *
 * 宿主只管"容器"：Android `setContent { App() }`、桌面 `Window { App() }`、
 * Web `ComposeViewport { App() }`、iOS `ComposeUIViewController { App() }`。
 *
 * **容器不在这里启动**：各宿主入口调 `startBrickKoin()`（Android 在 `Application.onCreate`），
 * 这里也不再把容器"接进组合树"——Koin 4.2 起 Compose 默认就取全局容器，不负责 start / close。
 *
 * 为什么不让 `App()` 自己 start：
 * 1. Android 上 `Application.onCreate` 才是进程级时机，放 `setContent` 会被 Activity 重建反复 close/open，
 *    单例（HttpClient 的连接池）跟着一起重开；
 * 2. 非 UI 的入口（WorkManager、通知、ContentProvider）拿不到组合树，容器必须比 UI 活得更久；
 * 3. 预览/测试可以直接套一个自己的容器，不必改 `App()`。
 */
@Composable
fun App(
    /**
     * NavHost 建好之后回调一次，把返回栈交给宿主。
     *
     * 存在的唯一理由：web 端要靠它把浏览器历史接到导航图上（`navController.bindToBrowserNavigation()`）。
     * Android / 桌面 / iOS 保持默认空实现——它们不共享这份"历史"。
     */
    onNavHostReady: suspend (NavController) -> Unit = {},
) {
    // 这里不再套 `KoinContext { }`：Koin 4.2 把它标成 deprecated，理由是真的不需要了——
    // `LocalKoinScopeContext` 的默认值就是 `KoinPlatform.getKoin().scopeRegistry.rootScope`，
    // 而宿主早在组合之前就 `startBrickKoin()` 了，所以下面的 `koinInject()` / 登录页的 `koinViewModel()`
    // 直接从全局容器解析得到。@Preview 想脱离宿主预览，用
    // `KoinApplicationPreview(application = { modules(appModule) }) { AppRoot() }`。
    AppRoot(onNavHostReady)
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
internal fun AppRoot(onNavHostReady: suspend (NavController) -> Unit = {}) {
    BrickTheme {
        // 全局能力在这里装完就往下传：主题 + 图片加载器。登录态决定"画哪棵树"，那是 AppSession 的事。
        //
        // 图片加载器放在**整棵树的最外层**：`SingletonImageLoader.setSafe` 只生效一次，
        // 放在登录页或主界面里都会随退出登录 / 重建被反复设置，内存缓存和进行中的请求跟着丢。
        val platform = koinInject<PlatformDefaults>()
        val http = koinInject<HttpClient>()

        BrickImageProvider(
            // cacheDir 来自平台（Android cacheDir / iOS 临时目录 / 桌面 ~/.brick-demo/cache，web 为 null）
            config = remember(platform) {
                BrickImageConfig(cacheDir = platform.cacheDir, crossfadeMillis = 150)
            },
            // 和业务请求是**同一个** HttpClient 实例：同一套引擎、超时、代理、证书、日志，
            // 图片和接口不会各说各话（"接口能过、图片 403"就是分开两套网络栈造成的）
            httpClient = http,
        ) {
            AppSession(onNavHostReady)
        }
    }
}

/**
 * 登录态 → 三棵树（首帧转圈 / 登录页 / 主壳）。
 *
 * 单独一个函数是因为 [AppRoot] 现在只负责"装全局能力"，把登录态分支留在里面会让
 * 两种关注点混在一个函数里，也会让 provider 那段无谓地缩进一层。
 */
@Composable
private fun AppSession(onNavHostReady: suspend (NavController) -> Unit = {}) {
    val session = koinInject<Session>()
    val state by session.state.collectAsState()

    // 启动读一次本地登录态。restore() 幂等：重组 / Activity 重建重复调也不会反复读 Keystore
    LaunchedEffect(session) { session.restore() }

    // 先取成局部变量再 when：`state` 是委托属性（by collectAsState()），直接在里面智能转换不成立
    when (val current = state) {
        SessionState.Unknown -> BootScreen()
        // 带上退出原因：刷新被后端拒绝（EXPIRED）或被踢（REVOKED）时，登录页要解释一句，
        // 否则用户只会觉得"我明明登录着，怎么突然回登录页了"
        is SessionState.LoggedOut -> LoginScreen(reason = current.reason)
        is SessionState.LoggedIn -> MainScaffold(onNavHostReady)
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
private fun MainScaffold(onNavHostReady: suspend (NavController) -> Unit = {}) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    // AppNavigator 的实现只在这建一次，往下传；feature 只认接口，不认 NavController
    val navigator = remember(nav) { NavControllerNavigator(nav) }

    // LaunchedEffect 在组合提交之后才跑，这时 NavHost 的图已经建好，绑定浏览器历史不会丢首个 route
    LaunchedEffect(nav) { onNavHostReady(nav) }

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
