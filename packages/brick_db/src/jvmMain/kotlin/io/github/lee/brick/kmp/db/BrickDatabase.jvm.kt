package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.sqlite.cipher.sqliteCipher

/** 桌面三平台（macOS / Linux / Windows）：同一份 JVM 实现，SQLCipher。 */
actual suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): BrickSql = sqliteCipher(
    url = config.cipherUrl(directory),
    password = config.passphrase.orEmpty(),
    options = config.cipherOptions(),
)
