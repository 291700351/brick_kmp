package io.github.lee.brick.kmp.log

import android.util.Log

/**
 * Android 直接进 Logcat。
 *
 * tag 会被截到 23 字符以内：Android 9 以前超长 tag 会抛 IllegalArgumentException，
 * 现在虽然不抛了，但长 tag 在 Logcat 里显示不全，截短反而更好读。
 */
actual fun platformLogger(): Logger = object : Logger {

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val safeTag = if (tag.length > MAX_TAG_LENGTH) tag.substring(0, MAX_TAG_LENGTH) else tag
        when (level) {
            LogLevel.VERBOSE -> Log.v(safeTag, message, throwable)
            LogLevel.DEBUG -> Log.d(safeTag, message, throwable)
            LogLevel.INFO -> Log.i(safeTag, message, throwable)
            LogLevel.WARN -> Log.w(safeTag, message, throwable)
            LogLevel.ERROR -> Log.e(safeTag, message, throwable)
            LogLevel.NONE -> Unit
        }
    }
}

/**
 * 23 是 `android.util.Log` 的 tag 上限。
 *
 * 不能用 `Log.MAX_TAG_LENGTH`：那个常量在 AOSP 里是 `@hide`，**不在公开 SDK 的 android.jar 里**，
 * 引用会直接 `Unresolved reference`（只在系统内部代码可见）。只能自己写死这个数字。
 *
 * 也不能写成匿名 object 里的 `companion object`：Kotlin 不允许 object 表达式带伴生对象。
 */
private const val MAX_TAG_LENGTH: Int = 23
