package io.github.lee.brick.kmp.db

/**
 * 打开一个库需要的参数。**文件名和口令分开传**，口令由 App 自己托管（见 README「口令放哪」），
 * 库不负责保存它。
 *
 * @param fileName 库文件名，如 `"brick.db"`。放哪个目录由各平台的 `*DatabaseDirectory()` 决定
 * @param passphrase SQLCipher 的 `PRAGMA key`。`null` / 空串 = **不加密**的明文库，
 *   只建议用于开发期，或"把已有明文库原样打开、迁移加密"这一次性场景
 * @param maxConnections 连接池大小。SQLite 的写是整库级锁，写多的业务调大没意义；
 *   读多写少可以到 4~8
 */
data class BrickDatabaseConfig(
    val fileName: String,
    val passphrase: String? = null,
    val maxConnections: Int = 1,
) {

    /** 空口令在 SQLCipher 里等价于明文库。 */
    val isEncrypted: Boolean get() = !passphrase.isNullOrEmpty()

    init {
        require(fileName.isNotBlank()) { "fileName 不能为空" }
        require('/' !in fileName) { "fileName 只写文件名，不带目录" }
        require(maxConnections >= 1) { "maxConnections 至少为 1" }
        require(passphrase == null || '\u0000' !in passphrase) {
            "SQLCipher 口令不能包含 NUL（U+0000）；随机字节请转成 hex / base64 再传"
        }
    }
}
