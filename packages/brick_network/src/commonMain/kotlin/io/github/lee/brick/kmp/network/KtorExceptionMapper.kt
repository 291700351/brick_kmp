package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.DefaultExceptionMapper
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ExceptionMapper
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException

object KtorExceptionMapper : ExceptionMapper {

    override fun map(t: Throwable): AppException = when (t) {
        is HttpRequestTimeoutException -> AppException(ErrorCode.TIMEOUT, "请求超时，请稍后重试", t)
        is ConnectTimeoutException -> AppException(ErrorCode.TIMEOUT, "连接超时，请检查网络", t)
        is SocketTimeoutException -> AppException(ErrorCode.TIMEOUT, "读取超时，请稍后重试", t)
        else -> DefaultExceptionMapper.map(t)
    }
}
