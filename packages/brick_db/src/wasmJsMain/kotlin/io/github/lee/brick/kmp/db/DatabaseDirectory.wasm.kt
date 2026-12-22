package io.github.lee.brick.kmp.db

/**
 * Web 没有目录：库文件平铺在源站 OPFS 根下，靠 [BrickDatabaseConfig.fileName] 区分。
 *
 * 保留这个函数是为了让"选目录"这件事在 commonMain 里形状一致（`platformDirectory()` 之类的
 * expect 适配不必在 wasm 上分叉），实际值会被 [openBrickDatabase] 忽略。
 */
fun webDatabaseDirectory(): String = ""
