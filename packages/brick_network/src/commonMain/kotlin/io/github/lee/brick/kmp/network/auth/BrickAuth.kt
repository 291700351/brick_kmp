package io.github.lee.brick.kmp.network.auth

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.d
import io.github.lee.brick.kmp.log.w
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.util.AttributeKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/** BrickAuth 的配置。默认值就是"标准 JWT + Bearer"那一套。 */
class BrickAuthConfig {

    /** 必填：业务侧注入。 */
    lateinit var tokenProvider: TokenProvider

    var headerName: String = HttpHeaders.Authorization

    /** 直接拼在 token 前面；后端要裸 token 就传空串。 */
    var headerPrefix: String = "Bearer "

    /** 哪些状态码算"该刷新了"。默认只有 401。 */
    var refreshStatus: Set<Int> = setOf(401)

    /** 一个请求最多重放几次。大于 1 没有意义：刷新成功仍 401 说明是权限问题，重试只是多打几次后端。 */
    var maxReplay: Int = 1
}

/** 记住这个请求当时用的是哪个 token：只有"确实过期"才刷新，别人已经刷过了就直接重放。 */
private val UsedTokenKey = AttributeKey<String>("BrickAuthUsedToken")

private val ReplayCountKey = AttributeKey<Int>("BrickAuthReplayCount")

/**
 * 鉴权插件：请求自动带 token，遇到 401 刷新一次并重放。
 *
 * 三件 Ktor 官方 `Auth` 插件不替你解决、但一上量就会出问题的事：
 *
 * 1. **并发 401 只刷一次**。首屏经常同时发 5 个请求，一起 401，一起调 `refresh()` 就是 5 次刷新，
 *    其中 4 次会拿旧 refresh token 把新 token 顶掉。这里用 `Mutex` + "进锁后再看一眼 token 是否已变"
 *    把刷新串行化：第一个真的刷，后面进锁的发现 token 已经变了，直接重放；
 * 2. **不让刷新绕成死循环**。`refresh()` 必须用**不带本插件**的客户端，否则刷新请求 401 会再触发刷新。
 *    这一条只能靠约定 + 文档，插件管不到你注入的 provider 用什么客户端；
 * 3. **token 自动登记脱敏**。拿到 token 就 `BrickLog.addSecret`，日志里不会出现原文——
 *    漏一次就是事故，不如在"拿到 token"的唯一入口登记。
 *
 * 用法：
 * ```kotlin
 * val client = createHttpClient(tokenProvider = session)   // 推荐：一次装好
 * HttpClient(engine) { brickDefaults(); install(BrickAuth) { tokenProvider = session } }
 * ```
 */
val BrickAuth = createClientPlugin("BrickAuth", ::BrickAuthConfig) {

    val provider = pluginConfig.tokenProvider
    val headerName = pluginConfig.headerName
    val headerPrefix = pluginConfig.headerPrefix
    val refreshStatus = pluginConfig.refreshStatus
    val maxReplay = pluginConfig.maxReplay

    // 同一时刻只有一个协程在刷 token
    val refreshMutex = Mutex()

    onRequest { request, _ ->
        applyAuthHeader(request, headerName, headerPrefix, provider.accessToken())
    }

    on(Send) { request ->
        var call = proceed(request)

        val replayCount = request.attributes.getOrNull(ReplayCountKey) ?: 0
        if (call.response.status.value !in refreshStatus || replayCount >= maxReplay) {
            return@on call
        }

        val staleToken = request.attributes.getOrNull(UsedTokenKey)
        if (!refreshIfNeeded(provider, refreshMutex, staleToken)) return@on call

        // 旧响应必须先读掉：body 不消费，连接就不会还回池子，长连接会被慢慢占满。
        // 这里不用 runCatching：它的 Result 在语句位置会触发 "Unused return value" 警告，
        // 而这个 Result 本来就要丢；取消异常必须原样抛出，否则会把协程取消吞掉。
        try {
            call.response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            BrickLog.w(TAG, "读取被丢弃的 401 响应体失败：${e.message}")
        }

        applyAuthHeader(request, headerName, headerPrefix, provider.accessToken())
        request.attributes.put(ReplayCountKey, replayCount + 1)
        BrickLog.d(TAG, "401 后已刷新并重放：${request.method.value} ${request.url.buildString()}")
        call = proceed(request)
        call
    }
}

/**
 * 只在"确实需要"时刷：先无锁看一眼 token 是否已被别人换掉，没有才排队进锁。
 *
 * 这一步是并发 401 的关键——纯 `mutex.withLock { refresh() }` 会让 5 个请求**依次**刷 5 次，
 * 每次都用同一个旧 refresh token 去换，后 4 次必然失败并把用户的登录态搞挂。
 */
private suspend fun refreshIfNeeded(
    provider: TokenProvider,
    mutex: Mutex,
    staleToken: String?,
): Boolean {
    val current = provider.accessToken()
    if (current != null && current != staleToken) return true

    return mutex.withLock {
        // 排队进来的第一个负责刷；后面的进锁后再看一次，token 变了就不刷
        val insideToken = provider.accessToken()
        if (insideToken != null && insideToken != staleToken) {
            true
        } else {
            provider.refresh()
        }
    }
}

private fun applyAuthHeader(
    request: HttpRequestBuilder,
    headerName: String,
    headerPrefix: String,
    token: String?,
) {
    request.headers.remove(headerName)
    if (token == null) return
    request.headers.append(headerName, headerPrefix + token)
    request.attributes.put(UsedTokenKey, token)
    // token 一旦用过就可能出现在任何一条日志里，先登记再发
    BrickLog.addSecret(token)
}

private const val TAG = "BrickAuth"
