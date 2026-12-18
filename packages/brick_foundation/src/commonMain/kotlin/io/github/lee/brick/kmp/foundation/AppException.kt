package io.github.lee.brick.kmp.foundation

class AppException(
    val code: Int, val msg: String, cause: Throwable? = null
) : Exception(msg, cause) {
    override fun toString(): String = "AppException(code=$code, message=$msg)"
}