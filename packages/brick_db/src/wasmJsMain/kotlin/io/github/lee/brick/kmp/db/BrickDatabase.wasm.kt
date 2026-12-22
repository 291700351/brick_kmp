package io.github.lee.brick.kmp.db

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.w
import io.github.smyrgeorge.sqlx4k.sqlite.sqlite

private const val TAG = "BrickDb"

/**
 * Web：官方 `@sqlite.org/sqlite-wasm` 跑在 Web Worker 里，库文件落在源站 OPFS，刷新后仍在。
 *
 * **没有加密**：`sqlx4k-sqlite-cipher` 不发 wasm 产物，所以这里的文件是明文的。
 * `passphrase` 非空时打一条 WARN 而不是抛异常——不然一份 commonMain 代码没法同时跑三端和浏览器，
 * 而"悄悄降级"比"崩掉"更糟，所以要有声音。
 *
 * @param directory 忽略：OPFS 里按 [BrickDatabaseConfig.fileName] 平铺
 */
actual suspend fun openBrickDatabase(
    directory: String,
    config: BrickDatabaseConfig,
): BrickSql {
    if (config.isEncrypted) {
        BrickLog.w(TAG, "浏览器端不支持库文件加密，passphrase 已忽略（OPFS 里的 ${config.fileName} 是明文）")
    }
    return sqlite(url = config.webUrl(), options = config.webOptions())
}
