package io.github.lee.brick.kmp.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds

class SingleFlightTest {

    @Test
    fun concurrentSameKeyRunsBlockOnce() = runTest {
        val sf = SingleFlight()
        var runs = 0

        val results = (1..3)
            .map { async { sf.run("profile:1") { delay(100.milliseconds); runs++; "v" } } }
            .awaitAll()

        assertEquals(1, runs)
        assertEquals(listOf("v", "v", "v"), results)
        assertEquals(0, sf.inFlightCount())
    }

    @Test
    fun differentKeysRunIndependently() = runTest {
        val sf = SingleFlight()
        var runs = 0
        listOf("a", "b")
            .map { key -> async { sf.run(key) { delay(50.milliseconds); runs++; key } } }
            .awaitAll()
        assertEquals(2, runs)
    }

    @Test
    fun failureIsSharedWithAllJoiners() = runTest {
        val sf = SingleFlight()
        val jobs = (1..3).map {
            async { runCatching { sf.run("boom") { delay(50.milliseconds); throw IOException("down") } } }
        }.awaitAll()

        jobs.forEach { assertFailsWith<IOException> { it.getOrThrow() } }
        assertEquals(0, sf.inFlightCount(), "异常后也要清掉 in-flight 记录")
    }

    @Test
    fun sequentialCallsRunAgainAfterCompletion() = runTest {
        val sf = SingleFlight()
        var runs = 0
        repeat(2) { sf.run("k") { runs++ } }
        assertEquals(2, runs)
    }
}
