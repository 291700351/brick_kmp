package io.github.lee.brick.kmp.log

// js 目标的 stdlib 自带 `console`（external val + Console 接口），直接调，不引任何依赖。
internal actual fun consoleDebug(line: String) {
    console.debug(line)
}

internal actual fun consoleInfo(line: String) {
    console.info(line)
}

internal actual fun consoleWarn(line: String) {
    console.warn(line)
}

internal actual fun consoleError(line: String) {
    console.error(line)
}
