package io.github.lee.brick.kmp.db

import kotlin.random.Random

/**
 * 口令生成。**只负责生成安全随机串，不负责保存**——存在哪儿决定加密是否真的成立
 * （明文存在 SharedPreferences / DataStore 里等于没加密），见 README「口令放哪」。
 */
object DatabasePassphrases {

    /**
     * 生成 [bytes] 字节（默认 32 = 256 bit）随机口令，hex 编码。
     *
     * 为什么不直接给 `ByteArray`：SQLCipher 的 `PRAGMA key` 是字符串，原始字节里可能出现
     * NUL（U+0000）把口令截断，hex / base64 能保证不出现这个问题。
     */
    fun random(bytes: Int = 32): String {
        require(bytes >= 16) { "口令至少 16 字节（128 bit）" }
        val out = StringBuilder(bytes * 2)
        for (b in Random.nextBytes(bytes)) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private const val HEX: String = "0123456789abcdef"
}
