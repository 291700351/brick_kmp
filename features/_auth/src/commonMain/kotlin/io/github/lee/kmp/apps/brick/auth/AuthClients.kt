package io.github.lee.kmp.apps.brick.auth

/**
 * "不带 `BrickAuth` 的客户端"在容器里的 qualifier。
 *
 * 为什么单独一个文件：`AuthDi.kt` 会因为 `viewModelOf` 把 Koin 的 viewmodel 扩展拉进来，
 * 而这个常量被 `appModule` 和测试两边引用，不该顺手带一串依赖。
 *
 * 为什么放 feature 里而不是 `:core`：只有登录这条链路关心"刷新要用裸客户端"，
 * 放 core 会让所有模块都看到一个自己用不上的常量。
 */
const val AUTH_RAW_CLIENT: String = "auth-raw-client"
