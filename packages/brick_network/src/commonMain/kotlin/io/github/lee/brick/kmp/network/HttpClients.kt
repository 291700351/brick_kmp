package io.github.lee.brick.kmp.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * 统一客户端配置，引擎自选（Darwin / OkHttp / Curl / Js 由各端 App 决定）：
 *     HttpClient(Darwin) { brickDefaults() }
 */
fun HttpClientConfig<*>.brickDefaults(
    json: Json = BrickJson,
    requestTimeoutMillis: Long = 15_000L,
    connectTimeoutMillis: Long = 10_000L,
    socketTimeoutMillis: Long = 15_000L,
) {
    expectSuccess = false
    install(ContentNegotiation) { json(json) }
    install(HttpTimeout) {
        this.requestTimeoutMillis = requestTimeoutMillis
        this.connectTimeoutMillis = connectTimeoutMillis
        this.socketTimeoutMillis = socketTimeoutMillis
    }
}