package io.github.lee.kmp.apps.baby.core

/**
 * 类型化导航接口：core 定义，app 层实现（包着 NavController）。
 *
 * feature 不认识 NavController，页面只收 `() -> Unit` 回调，所以 `@Preview` 和测试里能直接跑。
 */
interface AppNavigator {

    /** 返回上一页。栈底时由宿主兜底（Android 交给系统返回键）。 */
    fun back()
}
