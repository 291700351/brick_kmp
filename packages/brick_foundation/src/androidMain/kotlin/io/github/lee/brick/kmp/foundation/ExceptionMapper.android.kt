package io.github.lee.brick.kmp.foundation

import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal actual fun mapPlatformException(t: Throwable): AppException? = when (t) {
    is UnknownHostException -> AppException(ErrorCode.NETWORK, "网络不可用，请检查连接", t)
    is SocketTimeoutException -> AppException(ErrorCode.TIMEOUT, "请求超时，请稍后重试", t)
    is ConnectException -> AppException(ErrorCode.NETWORK, "连接服务器失败", t)
    is SSLException -> AppException(ErrorCode.NETWORK, "安全连接建立失败", t)
    is SocketException -> AppException(ErrorCode.NETWORK, "连接已断开", t)
    else -> null
}
