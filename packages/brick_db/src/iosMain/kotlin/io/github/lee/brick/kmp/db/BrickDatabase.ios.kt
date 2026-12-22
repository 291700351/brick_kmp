package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.sqlite.cipher.sqliteCipher

/** iOS：SQLCipher。 */
actual suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): BrickSql = sqliteCipher(
    url = config.cipherUrl(directory),
    password = config.passphrase.orEmpty(),
    options = config.cipherOptions(),
)
