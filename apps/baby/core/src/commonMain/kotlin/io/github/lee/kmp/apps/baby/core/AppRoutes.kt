package io.github.lee.kmp.apps.baby.core

/**
 * 路由常量。v1 只有一个页面：时间线（记录 + 今日摘要都在这一页），
 * 拆页（历史、生长曲线、疫苗计划）时在这里加常量，页面之间仍然只通过 [AppNavigator] 跳。
 */
object AppRoutes {
    const val TIMELINE = "timeline"
}
