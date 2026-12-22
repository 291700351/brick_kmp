package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.brick.kmp.log.BrickLog
import io.github.lee.brick.kmp.log.e
import io.github.lee.brick.kmp.secrets.SecretStore
import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.DiaperDetail
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import io.github.lee.kmp.apps.baby.feature.track.model.FeedDetail
import io.github.lee.kmp.apps.baby.feature.track.model.Timeline
import io.github.lee.kmp.apps.baby.feature.track.model.TodaySummary
import io.github.lee.kmp.apps.baby.feature.track.model.nowMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** 一屏需要的全部数据。UI 只读这个结构，不直接碰 DAO。 */
data class TrackScreen(
    val summary: TodaySummary,
    val events: List<BabyEvent>,
    val now: Long,
)

/**
 * 记录业务：**每一次操作 = 一条新事件或就地改一条事件**，没有"当前状态"表。
 *
 * 为什么不做 `current_sleep` 之类的状态表：状态表要和事件表保持一致，两边都能写就一定有一天不一致；
 * 而"正在睡"完全可以由"kind=sleep 且 ended_at is null"推导出来，多一张表只是多一个 bug 源。
 */
class TrackRepository(
    private val database: BabyDatabase,
    private val secrets: SecretStore,
    private val clock: () -> Long = ::nowMillis,
) {

    private val writeLock = Mutex()

    private suspend fun dao(): EventDao = EventDao(database.db())

    suspend fun load(): Result<TrackScreen> = runCatching {
        val now = clock()
        val events = dao().listSince(now - Timeline.WINDOW_MILLIS).getOrThrow()
        TrackScreen(
            summary = Timeline.summary(events, now),
            events = Timeline.recent(events, now),
            now = now,
        )
    }.onFailure { BrickLog.e(TAG, "读取时间线失败", it) }

    /** 母乳：左边/右边 + 分钟数。 */
    suspend fun feedBreast(side: String, minutes: Int): Result<Unit> = pointEvent(
        kind = EventKind.FEED,
        detail = FeedDetail.breast(side, minutes),
    )

    /** 瓶喂：毫升数。 */
    suspend fun feedBottle(millilitre: Int): Result<Unit> = pointEvent(
        kind = EventKind.FEED,
        detail = FeedDetail.bottle(millilitre),
    )

    suspend fun diaper(detail: String): Result<Unit> = pointEvent(kind = EventKind.DIAPER, detail = detail)

    /**
     * 开始一次睡眠。已经在睡就什么都不做——重复点是手指抖，不该记出两条睡眠。
     */
    suspend fun startSleep(): Result<Unit> = writeLock.withLock {
        runCatching {
            val dao = dao()
            if (dao.ongoingSleep().getOrThrow() != null) return@runCatching
            val now = clock()
            dao.upsert(
                BabyEvent(
                    id = newId(now),
                    kind = EventKind.SLEEP,
                    startedAt = now,
                    endedAt = null,
                    updatedAt = now,
                ),
            ).getOrThrow()
        }.onFailure { BrickLog.e(TAG, "开始睡眠失败", it) }
    }

    /** 结束正在进行的睡眠。没有进行中的就什么都不做（用户可能连点两下）。 */
    suspend fun endSleep(): Result<Unit> = writeLock.withLock {
        runCatching {
            val dao = dao()
            val ongoing = dao.ongoingSleep().getOrThrow() ?: return@runCatching
            val now = clock()
            dao.upsert(ongoing.copy(endedAt = now, updatedAt = now)).getOrThrow()
        }.onFailure { BrickLog.e(TAG, "结束睡眠失败", it) }
    }

    suspend fun exportSnapshot(): Result<String> = runCatching {
        val now = clock()
        val events = dao().listAll().getOrThrow()
        SyncCodec.encode(events, now, deviceId())
    }.onFailure { BrickLog.e(TAG, "导出快照失败", it) }

    /**
     * 导入另一台设备/另一个家庭成员发来的快照，按 last-write-wins 合并。
     *
     * 只写回"新增 + 更新"的那些：全部 upsert 一遍也能得到同样结果，但会把每条的 updated_at
     * 附近的行都改写一次，白白制造写入放大（SQLite 的写是整库锁）。
     */
    suspend fun importSnapshot(text: String): Result<MergeResult> = writeLock.withLock {
        runCatching {
            val remote = SyncCodec.decode(text).toEvents()
            val dao = dao()
            val local = dao.listAll().getOrThrow()
            val merged = SyncCodec.merge(local = local, remote = remote)

            val fresh = local.associateBy { it.id }
            val toWrite = merged.events.filter { event ->
                val old = fresh[event.id]
                old == null || event.updatedAt > old.updatedAt
            }
            if (toWrite.isNotEmpty()) dao.upsertAll(toWrite).getOrThrow()

            merged
        }.onFailure { BrickLog.e(TAG, "导入快照失败", it) }
    }

    /** 设备标识：只为日志/排障可读，冲突解决只看各条的 updated_at。 */
    private suspend fun deviceId(): String =
        secrets.getString(KEY_DEVICE_ID)
            ?: "dev-${Random.nextLong().toULong().toString(16)}".also { secrets.putString(KEY_DEVICE_ID, it) }

    private suspend fun pointEvent(kind: EventKind, detail: String?): Result<Unit> = writeLock.withLock {
        runCatching {
            val now = clock()
            dao().upsert(
                BabyEvent(
                    id = newId(now),
                    kind = kind,
                    // 一次性事件：startedAt 和 endedAt 同值，时长统计天然为 0，不会污染"睡了多少"
                    startedAt = now,
                    endedAt = now,
                    detail = detail,
                    updatedAt = now,
                ),
            ).getOrThrow()
        }.onFailure { BrickLog.e(TAG, "记录 ${kind.wire} 失败", it) }
    }

    /**
     * id 里带时间戳 + 随机后缀。
     *
     * 不用 UUID：v1 不需要全局唯一性证明，只要"两台设备离线各记一条不会撞"，
     * 时间戳 + 64 位随机已经足够；真接服务端时换成 UUID 也只是改这一行。
     */
    private fun newId(now: Long): String = "e$now-${Random.nextLong().toULong().toString(16)}"

    private companion object {
        const val TAG = "TrackRepo"
        const val KEY_DEVICE_ID = "device.id"
    }
}

/** UI 层用的尿布选项，避免页面里散落魔法字符串。 */
object DiaperOptions {
    val all: List<Pair<String, String>> = listOf(
        DiaperDetail.PEE to "尿",
        DiaperDetail.POO to "便",
        DiaperDetail.BOTH to "尿+便",
    )
}
