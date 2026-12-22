package io.github.lee.kmp.apps.notes.core

/**
 * 类型化导航接口：core 定义，app 层实现（包着 NavController）。
 *
 * 为什么 feature 不直接拿 `NavController`：
 * 1. 页面会绑死宿主导航，`@Preview` 和测试里跑不起来；
 * 2. 每个 feature 都得认识整张路由表；
 * 3. 以后换导航实现（多栈、Tab 各自保留栈）要改所有 feature。
 *
 * 使用规则：
 * - **页面（`XxxScreen`）只收 `() -> Unit` / `(T) -> Unit` 回调**，连这个接口都不认识；
 * - feature 的 `NavGraphBuilder` 扩展拿 [AppNavigator]，把方法引用透给页面。
 */
interface AppNavigator {

    /** 返回上一页。栈底时 `popBackStack` 返回 false，Android 交给系统返回键兜底。 */
    fun back()

    /** 打开 hello 详情页。演示"跨 feature 的类型化跳转"，新路由照这个加。 */
    fun openHelloDetail(id: String)
}
