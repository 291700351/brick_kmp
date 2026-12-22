package io.github.lee.brick.kmp.db

import io.github.smyrgeorge.sqlx4k.impl.migrate.MigrationFile

/**
 * 一条版本化迁移。`version` 只增不改：已经发布出去的脚本改了也不会重跑，新旧库会悄悄分叉。
 *
 * @param version 从 1 开始，必须唯一
 * @param name 短名，只影响迁移文件名，写 `add_note_table` 这种
 * @param sql 一条或多条 DDL（sqlx4k 会按语句切开执行）
 */
class BrickMigration(
    val version: Int,
    val name: String,
    val sql: String,
) {
    init {
        require(version >= 1) { "version 从 1 开始" }
        require(name.isNotBlank() && '/' !in name) { "name 不能为空，也不能带 /" }
        require(sql.isNotBlank()) { "sql 不能为空" }
    }

    /** sqlx4k 要求 `<version>_<name>.sql`，并且按版本号排序执行。 */
    internal val fileName: String get() = "${version}_$name.sql"
}

/**
 * 按版本顺序执行迁移，已跑过的自动跳过（sqlx4k 在库里维护自己的 `migrations` 表）。
 *
 * 面向 [BrickSql]（= `sqlx4k.Driver`）而不是某个具体驱动：浏览器没有文件系统去扫迁移目录，
 * 只能把 SQL 当参数传进来，这条路径恰好是所有目标都支持的。
 *
 * **不要套在自己的 transaction 里**：`migrate` 自己管事务，套一层会出现
 * "迁移记录回滚了但表已经建好"的错位。
 */
suspend fun BrickSql.applyMigrations(vararg migrations: BrickMigration): Result<Unit> {
    if (migrations.isEmpty()) return Result.success(Unit)
    val sorted = migrations.sortedBy { it.version }
    val duplicated = sorted.zipWithNext().firstOrNull { (a, b) -> a.version == b.version }
    require(duplicated == null) { "重复的迁移版本号：${duplicated?.first?.version}" }
    return migrate(files = sorted.map { MigrationFile(it.fileName, it.sql) }).map { }
}
