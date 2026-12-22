package io.github.lee.brick.kmp.db

/** 当前平台能不能把库文件本身加密。 */
enum class BrickDatabaseEncryption {

    /** 文件加密（SQLCipher）：Android / iOS / macOS / Linux / Windows。 */
    Supported,

    /**
     * 只有明文库：Web（wasmJs）。
     *
     * 上游没有 SQLCipher 的 wasm 产物。要在浏览器里也守住隐私，只能自己再做一层
     * "字段级加密"（口令派生密钥 + 逐字段 AES-GCM），那属于业务层，不属于这个库。
     */
    Unavailable,
}

/**
 * 查询当前平台的能力，**别在 UI 上假装**。
 *
 * 典型用法：设置页显示"本机数据库已加密 / 浏览器版不加密（仅本机缓存）"。
 */
expect val brickDatabaseEncryption: BrickDatabaseEncryption
