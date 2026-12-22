@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package io.github.lee.brick.kmp.log

// wasmJs 没有 `console`，只能用 @JsFun 把调用写成 JS 片段。
// 2.5.0 里 wasmJs 的 JS interop 仍是实验 API，文件级 opt-in 比给每个函数挂一遍干净，
// 也把实验面圈在这一个文件里——升级 Kotlin 时要改的只有这里。
internal actual fun consoleDebug(line: String) = jsConsoleDebug(line)

internal actual fun consoleInfo(line: String) = jsConsoleInfo(line)

internal actual fun consoleWarn(line: String) = jsConsoleWarn(line)

internal actual fun consoleError(line: String) = jsConsoleError(line)

@JsFun("(s) => console.debug(s)")
private external fun jsConsoleDebug(s: String)

@JsFun("(s) => console.info(s)")
private external fun jsConsoleInfo(s: String)

@JsFun("(s) => console.warn(s)")
private external fun jsConsoleWarn(s: String)

@JsFun("(s) => console.error(s)")
private external fun jsConsoleError(s: String)
