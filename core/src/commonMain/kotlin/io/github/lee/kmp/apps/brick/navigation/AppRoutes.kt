package io.github.lee.kmp.apps.brick.navigation

/**
 * 全 app 的路由契约：字符串在这里，目标页面在各自 feature 里。
 *
 * 为什么集中在这里，而不是让 feature 互相 import：
 * feature A 要打开 feature B 的页面时，**不能** `implementation(project(":order"))`。
 * 那样会滚成一张网——改一个 DTO，全部 feature 跟着重编，第一个双向依赖出现后就没人收得住。
 * 真正共享的只有"路由字符串 + 参数 key"，提到 core，谁都能引用，谁都不认识谁的页面。
 *
 * 约定：
 * - 路径 `feature/<模块>/<页面>`，参数用 `{name}` 占位；
 * - 参数 key 只用 `ARG_*` 常量，页面里别写死 `"demoId"`；
 * - URL 编码在 feature 的构造器里做（core 保持零依赖，不引 ktor）；
 * - 加一条路由时，**同一个 commit** 里在 [AppNavigator] 加一个类型化方法。
 */
object AppRoutes {

    //== 已注册的路由（composable(route) 里用的就是这几个常量）=====================

    /** 起始页。占位实现见 `app/shared` 的 `HomeScreen`。 */
    const val HOME: String = "home"

    /** 演示列表：`features/demo` 模块。 */
    const val DEMO: String = "feature/demo"

    /** 演示详情：带一个路径参数，演示"跳转时传参"。 */
    const val ARG_DEMO_ID: String = "demoId"
    const val DEMO_DETAIL: String = "feature/demo/detail/{$ARG_DEMO_ID}"

    fun demoDetail(demoId: String): String = "feature/demo/detail/$demoId"

    //== 新增路由照这个格式写 ===================================================
    //
    // const val ARG_ORDER_ID: String = "orderId"
    // const val ORDER_DETAIL: String = "feature/order/detail/{$ARG_ORDER_ID}"
    // fun orderDetail(orderId: String): String = "feature/order/detail/${orderId.encodeURLParameter()}"
}
