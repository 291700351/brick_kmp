package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 家庭同步 **v1：快照文件 + last-write-wins**。
 *
 * 为什么先不做服务端：双人/多设备同步的真正难点不是协议，而是"谁在线、谁离线、冲突怎么解释"。
 * 一上来做服务端就要连带账号、鉴权、部署、备份，一个月都出不了第一版。
 * 家长的现实用法是"记录的人在手机上，另一个人拿同一台机器或者用微信传一下"，
 * 所以 v1 只做：导出 JSON → 对方导入 → 按 [BabyEvent.updatedAt] 合并。
 *
 * 什么时候换服务端：当"两台设备同时在线、要秒级看到对方记录"成为刚需时。
 * 那时这份 DTO 就是同步协议的消息体，[merge] 仍然是唯一的合并规则（服务端只负责转发和存）。
 */
@Serializable
data class Snapshot(
    val version: Int = 1,
    val exportedAt: Long,
    /** 导出方标识，只为日志可读；冲突解决不看它，只看 updatedAt。 */
    val deviceId: String,
    val events: List<EventDto>,
)

@Serializable
data class EventDto(
    val id: String,
    val kind: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val detail: String? = null,
    val updatedAt: Long,
    val deleted: Boolean = false,
)

/** 合并结果，用来给用户一句"导入了 12 条，更新 3 条，跳过 5 条"。 */
data class MergeResult(
    val events: List<BabyEvent>,
    val added: Int,
    val updated: Int,
    val skipped: Int,
)

object SyncCodec {

    private val json = Json {
        // 老版本导出的文件缺字段时不该炸；多余字段也不该炸（新版本导给老版本）
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(events: List<BabyEvent>, now: Long, deviceId: String): String =
        json.encodeToString(
            Snapshot(
                exportedAt = now,
                deviceId = deviceId,
                events = events.map { it.toDto() },
            ),
        )

    fun decode(text: String): Snapshot = json.decodeFromString<Snapshot>(text)

    /**
     * last-write-wins 合并，纯函数。
     *
     * 规则（每条都对应一个真实场景）：
     * - 本地没有这个 id → 收下；
     * - 远端 [BabyEvent.updatedAt] **严格大于**本地 → 用远端覆盖（同一毫秒视为相同，保留本地，避免无意义刷写）；
     * - 否则跳过。
     *
     * 删除用墓碑参与同一套比较：A 设备删了，B 设备后来编辑了同一条 → B 的 updatedAt 更大，
     * 记录会"复活"。这是 LWW 的固有语义，也是**正确的**——用户最后一次操作是编辑，就该保留它。
     */
    fun merge(local: List<BabyEvent>, remote: List<BabyEvent>): MergeResult {
        val byId = local.associateBy { it.id }.toMutableMap()
        var added = 0
        var updated = 0
        var skipped = 0

        remote.forEach { incoming ->
            val current = byId[incoming.id]
            when {
                current == null -> {
                    byId[incoming.id] = incoming
                    added++
                }

                incoming.updatedAt > current.updatedAt -> {
                    byId[incoming.id] = incoming
                    updated++
                }

                else -> skipped++
            }
        }

        return MergeResult(events = byId.values.toList(), added = added, updated = updated, skipped = skipped)
    }

    private fun BabyEvent.toDto(): EventDto = EventDto(
        id = id,
        kind = kind.wire,
        startedAt = startedAt,
        endedAt = endedAt,
        detail = detail,
        updatedAt = updatedAt,
        deleted = deleted,
    )

}

/**
 * 快照 → 事件。
 *
 * 放在 object 外面当扩展函数，调用点就是 `SyncCodec.decode(text).toEvents()`；
 * 塞进 object 里就得写 `with(SyncCodec) { decoded.toEvents() }`，纯属自找麻烦。
 *
 * 反序列化本身失败会抛异常，调用方负责包成用户可读的错误。
 */
fun Snapshot.toEvents(): List<BabyEvent> = events.map { dto ->
    BabyEvent(
        id = dto.id,
        kind = EventKind.of(dto.kind),
        startedAt = dto.startedAt,
        endedAt = dto.endedAt,
        detail = dto.detail,
        updatedAt = dto.updatedAt,
        deleted = dto.deleted,
    )
}
