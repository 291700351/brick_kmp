package io.github.lee.kmp.apps.brick.navigation

/**
 * 全 app 的路由契约：字符串在这里，目标页面在各自 feature 里。
 *
 * 为什么集中在这里，而不是让 feature 互相 import：
 * feature A 要打开 feature B 的页面时，**不能** `implementation(project(":order"))`。
 * 那样会滚成一张网——改一个 DTO，全部 feature 跟着重编，而且第一个双向依赖出现后就没人收得住了。
 * 真正共享的只有"路由字符串 + 参数 key"，提到 core，谁都能引用，谁都不认识谁的页面。
 *
 * 约定：
 * - 路径 `feature/<模块>/<页面>`，参数用 `{name}` 占位；
 * - 参数 key 只用 [ARG_*] 常量，页面里别写死 `"orderId"`；
 * - 构造器里对参数做 URL 编码（`io.ktor.http.encodeURLParameter()`，feature 有 ktor 依赖，core 保持零依赖）；
 * - 加一条路由时，**同一个 commit** 里在 [AppNavigator] 加一个类型化方法，否则调用方只能拿裸字符串。
 */
object AppRoutes {

    //== 已注册的路由（composable(route) 里用的就是这几个常量）=====================

    /** features/_feature 模板里的示例页。复制成新 feature 后改名。 */
    const val DEMO: String = "feature/demo"

    //== 新增路由照这个格式写（示例：订单详情）===================================
    //
    // const val ARG_ORDER_ID: String = "orderId"
    // const val ORDER_DETAIL: String = "feature/order/detail/{$ARG_ORDER_ID}"
    // fun orderDetail(orderId: String): String =
    //     "feature/order/detail/${orderId.encodeURLParameter()}"
}
