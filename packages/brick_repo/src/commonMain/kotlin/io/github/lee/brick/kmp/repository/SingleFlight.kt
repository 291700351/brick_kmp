package io.github.lee.brick.kmp.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 同一个 key 的并发调用只真正执行一次，其余调用共享同一结果。
 *
 * 适用：首页多张卡片同时订阅同一接口、按钮连点、下拉刷新与自动刷新撞在一起。
 * 不适用：带不同参数的请求（key 要能区分参数）、写操作（可能被误合并）。
 *
 * ```
 * private val sf = SingleFlight()
 * suspend fun profile(id: Long) = sf.run("profile:$id") { api.profile(id) }
 * ```
 *
 * 内部不持有 CoroutineScope：发起方在自己的协程里执行 block，跟随者 await。
 * 发起方被取消时 completeExceptionally 把取消传给跟随者，不会留下永久挂起的 await。
 */
class SingleFlight {

    private val mutex = Mutex()
    private val inFlight = mutableMapOf<Any, CompletableDeferred<Any?>>()

    suspend fun <T> run(key: Any, block: suspend () -> T): T {
        val (deferred, isOwner) = mutex.withLock {
            val existing = inFlight[key]
            if (existing != null) {
                existing to false
            } else {
                CompletableDeferred<Any?>().also { inFlight[key] = it } to true
            }
        }

        if (isOwner) {
            try {
                deferred.complete(block())
            } catch (e: Throwable) {
                deferred.completeExceptionally(e)
                throw e
            } finally {
                mutex.withLock { inFlight.remove(key) }
            }
        }

        @Suppress("UNCHECKED_CAST")
        return deferred.await() as T
    }

    /** 当前正在执行的 key 数量，仅用于测试与诊断。 */
    suspend fun inFlightCount(): Int = mutex.withLock { inFlight.size }
}
