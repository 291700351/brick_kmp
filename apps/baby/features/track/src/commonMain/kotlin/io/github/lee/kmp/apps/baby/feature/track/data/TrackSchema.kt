package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.brick.kmp.db.BrickMigration

/**
 * 库结构。**迁移只增不改**：已经发出去的版本号再改 SQL 不会重跑，新旧库会悄悄分叉。
 *
 * 为什么时间存 INTEGER 而不是 TEXT：SQLite 里 INTEGER 排序/比较最快，而且 sqlx4k 取出来
 * 统一是字符串，`asString().toLong()` 对十进制整数是精确的（DAO 的往返测试就是在钉这一点）。
 */
object TrackSchema {

    fun migrations(): Array<BrickMigration> = arrayOf(
        BrickMigration(
            version = 1,
            name = "create_event",
            sql = """
                create table baby_event(
                    id          text primary key,
                    kind        text not null,
                    started_at  integer not null,
                    ended_at    integer,
                    detail      text,
                    updated_at  integer not null,
                    deleted     integer not null default 0
                );
                create index idx_event_started on baby_event(started_at);
            """.trimIndent(),
        ),
    )
}
