package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.sqlite.cipher.sqliteCipher

/** Android：SQLCipher，口令走 `PRAGMA key`。 */
actual suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): BrickSql = sqliteCipher(
    // password 为空串 = 明文库，这是 SQLCipher 自己的约定，不是这里的特例
    url = config.cipherUrl(directory),
    password = config.passphrase.orEmpty(),
    options = config.cipherOptions(),
)
