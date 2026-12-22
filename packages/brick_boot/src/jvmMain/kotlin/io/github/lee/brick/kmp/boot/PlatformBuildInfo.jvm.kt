package io.github.lee.brick.kmp.boot

import io.github.lee.brick.kmp.config.BuildInfo

/**
 * 桌面（JVM）：没有"安装包"可查，退回一组固定值。
 *
 * 为什么不猜：`java.class.path` 里能翻到 jar 名，但那里没有版本号也没有"是不是 Debug"的语义，
 * 猜出来的结果只会让人在线上日志里看到错误的版本。正式发布桌面版时，让构建脚本从 jpackage
 * 生成的 manifest 读出来，显式传 `brickStart(..., buildInfo = ...)`。
 */
actual fun platformBuildInfo(): BuildInfo = BuildInfo(
    versionName = "0.1.0",
    versionCode = 1L,
    isDebug = true,
)
