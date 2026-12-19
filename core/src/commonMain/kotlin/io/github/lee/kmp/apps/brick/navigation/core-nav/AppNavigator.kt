package io.github.lee.kmp.apps.brick.navigation

/**
 * 类型化导航接口：core 定义，app 层实现（包着 NavController）。
 *
 * 为什么不让 feature 直接拿 `NavController`：
 * 1. feature 会绑死宿主导航，`@Preview` 和 sandbox 里根本跑不起来；
 * 2. 每个 feature 都得认识整张路由表（`AppRoutes` 几十条，还有别人的参数）；
 * 3. 换导航实现（多栈、手写 deep link、Tab 各自保留栈）要改所有 feature。
 * 换成接口以后，这些事全在 `NavControllerNavigator` 一个文件里。
 *
 * 使用规则：
 * - **页面（`XxxScreen`）只收 `() -> Unit` / `(T) -> Unit` 回调**，连这个接口都不认识；
 * - feature 的 `NavGraphBuilder` 扩展（`XxxNavigation.kt`）拿 [AppNavigator]，把方法引用透给页面；
 * - 返回值不走这里——B 选完东西回 A，用 `savedStateHandle`，在 A 自己的 route 上订阅。
 *
 * 加方法的口径：**只加"跨 feature 或需要控制栈"的动作**。
 * 同一 feature 内部的页面跳转，在 feature 自己的 nav graph 里注册，别污染这个接口。
 */
interface AppNavigator {

    /** 返回上一页。栈底时由宿主决定行为（Android 交给系统返回键，桌面/Web 可以忽略）。 */
    fun back()

    //== 每加一个"要跨 feature 打开的页面"，这里加一个类型化方法 ==================
    //
    // fun openOrderDetail(orderId: String)
}
