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

    private companion object {
        const val MAX_TAG_LENGTH = 23
    }
}
