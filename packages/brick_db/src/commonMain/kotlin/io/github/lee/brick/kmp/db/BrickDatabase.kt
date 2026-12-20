package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.ConnectionPool
import io.github.smyrgeorge.sqlx4k.sqlite.cipher.ISQLiteCipher
import io.github.smyrgeorge.sqlx4k.sqlite.cipher.sqliteCipher

/**
 * 打开（不存在则创建）一个 SQLite 库；[BrickDatabaseConfig.passphrase] 非空时**文件本身是加密的**。
 *
 * 为什么不做 `expect/actual` 工厂：各平台只差"文件放哪"，而路径就是字符串，没必要为它开
 * `expect class`。目录用各平台的 helper 拿（`jvmDatabaseDirectory` / `androidDatabaseDirectory` /
 * `iosDatabaseDirectory`），拼路径和打开只有这一份实现。
 *
 * 返回 sqlx4k 的 [ISQLiteCipher]：`execute` / `fetchAll` / `fetch` / `transaction` / `migrate` 都在它上面，
 * 再包一层只会把这些能力盖掉，还会让人以为"换了库"。
 *
 * **同一个库文件在进程内只能打开一次**（内部带连接池），请在依赖装配处做单例。
 *
 * @param directory 库文件所在目录的绝对路径（不带结尾斜杠）
 */
suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): ISQLiteCipher {
    require(directory.isNotBlank()) { "directory 不能为空" }
    return sqliteCipher(
        // password 为空串 = 明文库，这是 SQLCipher 自己的约定，不是这里的特例
        url = "sqlite://" + config.pathIn(directory),
        password = config.passphrase.orEmpty(),
        options = ConnectionPool.Options(maxConnections = config.maxConnections),
    )
}

/** 库文件的完整路径（只拼字符串，不碰文件系统；给日志、备份用）。 */
fun BrickDatabaseConfig.pathIn(directory: String): String =
    directory.trimEnd('/') + "/" + fileName
