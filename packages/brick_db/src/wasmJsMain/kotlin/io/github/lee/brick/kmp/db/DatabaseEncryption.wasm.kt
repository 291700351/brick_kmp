package io.github.lee.brick.kmp.db

/** 浏览器里没有 SQLCipher 的 wasm 产物，只有明文库。 */
actual val brickDatabaseEncryption: BrickDatabaseEncryption = BrickDatabaseEncryption.Unavailable
