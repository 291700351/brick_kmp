package io.github.lee.brick.kmp.foundation

/** wasmJs / js：浏览器抛的是 DOMException / Error，非 HTTP 失败已在 JS 层丢失，统一走兜底。 */
internal actual fun mapPlatformException(t: Throwable): AppException? = null
