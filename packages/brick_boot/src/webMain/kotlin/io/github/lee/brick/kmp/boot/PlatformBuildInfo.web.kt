package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.BuildInfo

/**
 * Web（js / wasmJs 共用）：浏览器里没有版本号的运行期来源，用固定值。
 *
 * 两个 Web 目标共用一份 actual：行为完全一致，各写一份只会让以后改一处漏一处。
 * 想按部署区分环境，用宿主自己的构建参数（比如 `-PbaseUrl=`）传进 `brickStart`，不要在这里猜。
 */
actual fun platformBuildInfo(): BuildInfo = BuildInfo(
    versionName = "0.1.0",
    versionCode = 1L,
    isDebug = true,
)
