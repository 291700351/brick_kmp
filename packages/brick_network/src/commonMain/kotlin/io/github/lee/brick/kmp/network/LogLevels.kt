package io.github.lee.brick.kmp.network

/**
 * `brick_log` 的 [LogLevel] → Ktor 的 `LogLevel`。
 *
 * 两者的档位**不是一一对应**的，直译会出错：
 *
 * | brick_log | ktor | 理由 |
 * |---|---|---|
 * | VERBOSE | `ALL` | 连 body 都打 |
 * | DEBUG | `HEADERS` | 请求行 + 头（token 由 `BrickAuth` 登记过，会被脱敏） |
 * | INFO | `INFO` | 只打请求行 |
 * | WARN / ERROR | `NONE` | Ktor 没有 WARN 档；**线上必须关**，日志里有 URL 和响应体 |
 * | NONE | `NONE` | — |
 *
 * 为什么放在库里而不是让 App 各写一份：`AppConfig.logLevel` 给的是 brick_log 的类型，
 * 而 `createHttpClient(logLevel = ...)` 要的是 Ktor 的类型，每个 App 都要写这段 `when`，
 * 写完还容易把 WARN 映射成 `INFO`（线上把请求日志留着）。
 */
fun io.github.lee.brick.kmp.log.LogLevel.toKtor(): io.ktor.client.plugins.logging.LogLevel =
    when (this) {
        io.github.lee.brick.kmp.log.LogLevel.VERBOSE -> io.ktor.client.plugins.logging.LogLevel.ALL
        io.github.lee.brick.kmp.log.LogLevel.DEBUG -> io.ktor.client.plugins.logging.LogLevel.HEADERS
        io.github.lee.brick.kmp.log.LogLevel.INFO -> io.ktor.client.plugins.logging.LogLevel.INFO
        io.github.lee.brick.kmp.log.LogLevel.WARN,
        io.github.lee.brick.kmp.log.LogLevel.ERROR,
        io.github.lee.brick.kmp.log.LogLevel.NONE,
        -> io.ktor.client.plugins.logging.LogLevel.NONE
    }
