package io.github.lee.kmp.apps.brick.navigation

/**
 * 类型化导航接口：core 定义，app 层实现（包着 NavController）。
 *
 * 为什么不让 feature 直接拿 `NavController`：
 * 1. feature 会绑死宿主导航，`@Preview` 和 sandbox 里根本跑不起来；
 * 2. 每个 feature 都得认识整张路由表；
 * 3. 换导航实现（多栈、Tab 各自保留栈）要改所有 feature。
 *
 * 使用规则：
 * - **页面（`XxxScreen`）只收 `() -> Unit` / `(T) -> Unit` 回调**，连这个接口都不认识；
 * - feature 的 `NavGraphBuilder` 扩展拿 [AppNavigator]，把方法引用透给页面；
 * - 返回值不走这里——B 选完东西回 A，用 `savedStateHandle`，在 A 自己的 route 上订阅。
 */
interface AppNavigator {

    /** 返回上一页。栈底时 `popBackStack` 返回 false，Android 交给系统返回键兜底。 */
    fun back()

    /** 打开演示详情（`features/demo`）。演示"跨 feature 的类型化跳转"。 */
    fun openDemoDetail(demoId: String)
}
