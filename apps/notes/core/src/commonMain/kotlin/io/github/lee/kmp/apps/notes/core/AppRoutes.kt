package io.github.lee.kmp.apps.notes.core

/**
 * 全 app 的路由契约。
 *
 * 约定：
 * - 路径写 `feature/<模块>/<页面>`，参数用 `{name}` 占位；
 * - 参数 key 只在这里定义 `ARG_*` 常量，页面里别写死字符串；
 * - 加一条路由时，**同一个 commit** 里在 [AppNavigator] 加一个类型化方法。
 */
object AppRoutes {

    /** 起始页，实现在 `features/hello`。 */
    const val HELLO: String = "feature/hello"

    /** 详情页：演示"跳转时带参数"。 */
    const val ARG_HELLO_ID: String = "helloId"
    const val HELLO_DETAIL: String = "feature/hello/detail/{$ARG_HELLO_ID}"

    fun helloDetail(id: String): String = "feature/hello/detail/$id"
}
