package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import io.github.smyrgeorge.sqlx4k.ResultSet
import io.github.smyrgeorge.sqlx4k.Statement
import io.github.smyrgeorge.sqlx4k.sqlite.cipher.ISQLiteCipher

/**
 * baby_event 表的读写。
 *
 * 只用**位置参数** `?` + `Statement.create(...).bind(i, v)`：命名参数在 sqlx4k 里也是走同一套
 * 渲染，但拼错一个 `:name` 会在运行期静默变成 null，位置参数错了至少 SQL 直接报错。
 *
 * **下标从 0 开始**（不是 JDBC 的 1）。sqlx4k 的 `bind` 内部只判 `0 <= i < 参数个数`，
 * 传 `bind(1, ...)` 起手会把 7 个 `?` 的最后一位越界，报 `PositionalParameterOutOfBounds: Index '7'`；
 * 更阴的是 6 个 `?` 时不会报错，只是整体错位一格。
 */
class EventDao(private val db: ISQLiteCipher) {

    suspend fun upsert(event: BabyEvent): Result<Unit> {
        val statement = Statement.create(
            "insert or replace into baby_event(id, kind, started_at, ended_at, detail, updated_at, deleted) " +
                "values (?, ?, ?, ?, ?, ?, ?)",
        )
            .bind(0, event.id)
            .bind(1, event.kind.wire)
            .bind(2, event.startedAt)
            .bindNullable(3, event.endedAt)
            .bindNullable(4, event.detail)
            .bind(5, event.updatedAt)
            .bind(6, if (event.deleted) 1 else 0)

        return db.execute(statement).map { }
    }

    suspend fun upsertAll(events: List<BabyEvent>): Result<Unit> =
        // transactionCatching 的 lambda 带 Transaction 接收者（不是参数），
        // 里面直接 execute 就是事务内的连接
        db.transactionCatching {
            events.forEach { event ->
                // 不用 getOrThrow()：它的返回值（受影响行数）会被 lambda 的 Unit 吞掉，
                // 编译器因此报 "Unused return value"。抛原始异常更直接，也让事务回滚。
                execute(statementFor(event)).exceptionOrNull()?.let { throw it }
            }
        }.map { }

    suspend fun listSince(since: Long): Result<List<BabyEvent>> =
        db.fetchAll(
            Statement.create(
                "select id, kind, started_at, ended_at, detail, updated_at, deleted " +
                    "from baby_event where started_at >= ? order by started_at",
            ).bind(0, since),
        ).map { resultSet -> resultSet.rows.map { it.toEvent() } }

    suspend fun listAll(): Result<List<BabyEvent>> =
        db.fetchAll("select id, kind, started_at, ended_at, detail, updated_at, deleted from baby_event;")
            .map { resultSet -> resultSet.rows.map { it.toEvent() } }

    /** 进行中的睡眠：可能有且只该有一条。合并过快照之后理论上会不止一条，调用方按开始时间取最晚的。 */
    suspend fun ongoingSleep(): Result<BabyEvent?> =
        db.fetchAll(
            Statement.create(
                "select id, kind, started_at, ended_at, detail, updated_at, deleted " +
                    "from baby_event where kind = ? and ended_at is null and deleted = 0 " +
                    "order by started_at desc limit 1",
            ).bind(0, EventKind.SLEEP.wire),
        ).map { resultSet -> resultSet.rows.firstOrNull()?.toEvent() }

    private fun statementFor(event: BabyEvent): Statement =
        Statement.create(
            "insert or replace into baby_event(id, kind, started_at, ended_at, detail, updated_at, deleted) " +
                "values (?, ?, ?, ?, ?, ?, ?)",
        )
            .bind(0, event.id)
            .bind(1, event.kind.wire)
            .bind(2, event.startedAt)
            .bindNullable(3, event.endedAt)
            .bindNullable(4, event.detail)
            .bind(5, event.updatedAt)
            .bind(6, if (event.deleted) 1 else 0)

    private fun Statement.bindNullable(index: Int, value: Long?): Statement =
        if (value == null) bindNull(index, Long::class) else bind(index, value)

    private fun Statement.bindNullable(index: Int, value: String?): Statement =
        if (value == null) bindNull(index, String::class) else bind(index, value)

    private fun ResultSet.Row.toEvent(): BabyEvent = BabyEvent(
        id = get("id").asString(),
        kind = EventKind.of(get("kind").asString()),
        startedAt = get("started_at").asString().toLong(),
        endedAt = get("ended_at").asStringOrNull()?.toLong(),
        detail = get("detail").asStringOrNull(),
        updatedAt = get("updated_at").asString().toLong(),
        deleted = get("deleted").asString().toInt() != 0,
    )
}
