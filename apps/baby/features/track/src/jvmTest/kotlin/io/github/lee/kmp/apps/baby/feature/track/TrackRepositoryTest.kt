package io.github.lee.kmp.apps.baby.feature.track

import io.github.lee.brick.kmp.secrets.SecretStore
import io.github.lee.kmp.apps.baby.feature.track.data.BabyDatabase
import io.github.lee.kmp.apps.baby.feature.track.data.TrackRepository
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import io.github.lee.kmp.apps.baby.feature.track.model.FeedDetail
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 测试用内存口令表：只关心"同一份口令能重开同一库"。 */
private class MemorySecrets : SecretStore {
    private val map = mutableMapOf<String, String>()
    override suspend fun getString(key: String): String? = map[key]
    override suspend fun putString(key: String, value: String) { map[key] = value }
    override suspend fun remove(key: String) { map.remove(key) }
}

/**
 * 真库往返：这条测试的价值全在"加密库 + INTEGER 列 + sqlx4k 取值为字符串"这段链路上——
 * 它在云主机跑得起来，就说明 Android/iOS 上同一个 DAO 不会因为 `asString().toLong()` 变形而崩。
 *
 * 需要 JDK 21：`brick_db` 的 JVM 产物是 Java 21 字节码。
 */
class TrackRepositoryTest {

    private val dir = Files.createTempDirectory("baby-db").toString()
    private var clockValue = 1_000_000L

    private fun repo(secrets: MemorySecrets = MemorySecrets()) = TrackRepository(
        database = BabyDatabase(secrets = secrets, directory = dir),
        secrets = secrets,
        clock = { clockValue },
    )

    @AfterTest
    fun cleanup() {
        Files.walk(java.nio.file.Path.of(dir)).sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
    }

    @Test
    fun `记录一次瓶喂后 时间线里读得回来`() = runTest {
        val repo = repo()
        clockValue = 1_000_000L
        repo.feedBottle(90).getOrThrow()

        val screen = repo.load().getOrThrow()
        assertEquals(1, screen.summary.feedCount)
        assertEquals(0, screen.summary.sinceLastFeedMinutes)
        assertEquals(FeedDetail.bottle(90), screen.events.single().detail)
        // SQLite 的 INTEGER 往返精度（这是 DAO 里 asString().toLong() 的关键断言）
        assertEquals(1_000_000L, screen.events.single().startedAt)
    }

    @Test
    fun `睡眠开始结束 一条记录 时长正确`() = runTest {
        val repo = repo()
        clockValue = 1_000_000L
        repo.startSleep().getOrThrow()
        assertNotNull(repo.load().getOrThrow().summary.sleepingSince, "开始后应处于睡眠中")

        clockValue = 1_000_000L + 45 * 60_000L
        repo.endSleep().getOrThrow()

        val screen = repo.load().getOrThrow()
        assertNull(screen.summary.sleepingSince)
        assertEquals(45L, screen.summary.sleepMinutes)
        assertEquals(1, screen.events.size, "开始+结束只能是一条事件")
        assertEquals(EventKind.SLEEP, screen.events.single().kind)
    }

    @Test
    fun `重复点开始不会记出两条睡眠`() = runTest {
        val repo = repo()
        repo.startSleep().getOrThrow()
        repo.startSleep().getOrThrow()
        repo.startSleep().getOrThrow()
        assertEquals(1, repo.load().getOrThrow().events.size)
    }

    @Test
    fun `没有进行中的睡眠时点结束是空操作`() = runTest {
        val repo = repo()
        repo.endSleep().getOrThrow()
        assertTrue(repo.load().getOrThrow().events.isEmpty())
    }

    @Test
    fun `导出再导入到另一个库 数据一致`() = runTest {
        val source = repo()
        source.feedBreast("L", 12).getOrThrow()
        source.diaper("BOTH").getOrThrow()
        val snapshot = source.exportSnapshot().getOrThrow()

        val target = TrackRepository(
            database = BabyDatabase(secrets = MemorySecrets(), directory = Files.createTempDirectory("baby-db2").toString()),
            secrets = MemorySecrets(),
            clock = { clockValue },
        )
        val merged = target.importSnapshot(snapshot).getOrThrow()
        assertEquals(2, merged.added)
        assertEquals(2, target.load().getOrThrow().events.size)
    }

    @Test
    fun `同一个库 换一次口令就解不开`() = runTest {
        val secretsA = MemorySecrets()
        repo(secretsA).feedBottle(60).getOrThrow()

        // 新口令 → 应该打不开（抛异常），而不是静默建一个空库
        val wrong = MemorySecrets()
        wrong.putString("db.passphrase", "definitely-wrong-passphrase")
        val result = repo(wrong).load()
        assertTrue(result.isFailure, "错误口令必须失败，不能当成空库")
    }
}
