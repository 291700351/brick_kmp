package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.ConnectionPool
import io.github.smyrgeorge.sqlx4k.Driver

/**
 * 一个已打开的库。**类型别名而不是自研包装**：`Driver` 上已经有
 * `execute` / `fetchAll` / `fetch` / `transaction` / `transactionCatching` / `migrate`，
 * 再包一层只会把这些能力盖住，还会让人以为"换了个数据库"。
 *
 * 为什么是 [Driver] 而不是三端过去用的 `ISQLiteCipher`：
 * `ISQLiteCipher` 和 web 用的 `ISQLite` 都只是 `Driver` 的空壳子接口（成员全在 `Driver` 上），
 * 浏览器又不存在 SQLCipher 的 wasm 产物。把公共类型收到共同父接口，
 * 同一份 commonMain 代码才能既在 Android 走加密、又在浏览器走 OPFS。
 *
 * 能力没有损失：类型换成 [BrickSql] 后 `ISQLiteCipher` 上的所有调用都还在。
 */
typealias BrickSql = Driver

/**
 * 打开（不存在则创建）一个库。**同一路径在进程内只能打开一次**（内部带连接池），
 * 请在依赖装配处做单例。
 *
 * 各端差异只有一处，但必须说清楚：
 * - Android / iOS / 桌面：SQLCipher，`passphrase` 非空时**文件本身加密**；
 * - Web（wasmJs）：官方 `@sqlite.org/sqlite-wasm` + OPFS，**文件是明文的**，
 *   `passphrase` 被忽略（上游没有 SQLCipher 的 wasm 产物）。用 [brickDatabaseEncryption] 判断，
 *   别在 UI 上假装浏览器版也加密。
 *
 * @param directory 库文件所在目录的绝对路径；**web 上被忽略**（OPFS 里按 [BrickDatabaseConfig.fileName] 平铺）
 */
expect suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): BrickSql

/** 库文件的完整路径（只拼字符串，不碰文件系统；给日志、备份用）。 */
fun BrickDatabaseConfig.pathIn(directory: String): String =
    directory.trimEnd('/') + "/" + fileName

/** 三端 SQLCipher 用的连接串。 */
internal fun BrickDatabaseConfig.cipherUrl(directory: String): String = "sqlite://" + pathIn(directory)

/** web 用的连接串：没有目录，只有 OPFS 根下的文件名。 */
internal fun BrickDatabaseConfig.webUrl(): String = "sqlite://" + fileName

/** 连接池参数（三端）。 */
internal fun BrickDatabaseConfig.cipherOptions(): ConnectionPool.Options =
    ConnectionPool.Options(maxConnections = maxConnections)

/**
 * web 的连接池参数：上游对文件库只开一个连接，`maxConnections > 1` 会被接受但不起作用，
 * 所以这里固定 1，避免配置项造成"我调大了就更快"的错觉。
 */
internal fun BrickDatabaseConfig.webOptions(): ConnectionPool.Options =
    ConnectionPool.Options(maxConnections = 1)
