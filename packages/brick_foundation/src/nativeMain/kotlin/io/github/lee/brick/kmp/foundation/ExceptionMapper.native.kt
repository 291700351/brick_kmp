package io.github.lee.brick.kmp.foundation

/**
 * Native 侧（含 iOS / macOS / Linux / Windows）不单独识别异常类型：
 * Ktor 的 Darwin / Curl 引擎已经把 NSURLError、curl 错误码统一包成 IOException，
 * commonMain 的 mapIoException 分支已经接住了。这里保持兜底返回 null。
 */
internal actual fun mapPlatformException(t: Throwable): AppException? = null
