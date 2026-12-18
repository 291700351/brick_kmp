package io.github.lee.brick.kmp.repository

import io.github.lee.brick.kmp.foundation.ApiResponse
import io.github.lee.brick.kmp.foundation.ErrorCode
import io.github.lee.brick.kmp.foundation.ResultStatus
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private data class User(val id: Long, val name: String)

class CacheThenRemoteTest {

    @Test
    fun emitsLoadingCacheThenFresh() = runTest {
        val emissions = cacheThenRemote(
            fromCache = { "cached" },
            fromRemote = { ApiResponse(code = 0, data = "fresh") },
        ).toList()

        assertEquals(3, emissions.size)
        assertIs<ResultStatus.Loading>(emissions[0])
        assertEquals("cached", assertIs<ResultStatus.Success<String>>(emissions[1]).data)
        assertEquals("fresh", assertIs<ResultStatus.Success<String>>(emissions[2]).data)
        assertNull(assertIs<ResultStatus.Success<String>>(emissions[2]).warning)
    }

    @Test
    fun remoteFailureKeepsCachedDataAsWarning() = runTest {
        val emissions = cacheThenRemote<String>(
            fromCache = { "cached" },
            fromRemote = { throw IOException("offline") },
        ).toList()

        assertTrue(emissions.none { it is ResultStatus.Failure }, "有缓存时不该发 Failure")
        val last = assertIs<ResultStatus.Success<String>>(emissions.last())
        assertEquals("cached", last.data)
        assertEquals(ErrorCode.NETWORK, last.warning?.code)
    }

    @Test
    fun remoteFailureWithoutCacheIsFailure() = runTest {
        val emissions = cacheThenRemote<String>(
            fromCache = { null },
            fromRemote = { throw IOException("offline") },
        ).toList()

        assertIs<ResultStatus.Loading>(emissions.first())
        assertEquals(ErrorCode.NETWORK, assertIs<ResultStatus.Failure>(emissions.last()).error.code)
    }

    @Test
    fun businessErrorWithoutCacheIsFailure() = runTest {
        val emissions = cacheThenRemote<User>(
            fromCache = { null },
            fromRemote = { ApiResponse(code = 10001, message = "token expired") },
        ).toList()

        assertEquals(10001, assertIs<ResultStatus.Failure>(emissions.last()).error.code)
    }

    @Test
    fun emptyCacheAndEmptyRemoteStayEmpty() = runTest {
        val emissions = cacheThenRemote<List<String>>(
            fromCache = { emptyList() },
            fromRemote = { ApiResponse(code = 0, data = emptyList()) },
            isEmpty = { it.isEmpty() },
        ).toList()

        assertIs<ResultStatus.Loading>(emissions[0])
        assertIs<ResultStatus.Empty>(emissions[1])
        assertIs<ResultStatus.Empty>(emissions[2])
    }

    @Test
    fun cacheIsWrittenOnRemoteSuccess() = runTest {
        var written: User? = null
        cacheThenRemote(
            fromCache = { null },
            fromRemote = { ApiResponse(code = 0, data = User(1, "lee")) },
            writeCache = { written = it },
        ).toList()

        assertEquals(User(1, "lee"), written)
    }

    @Test
    fun cacheReadFailureIsIgnored() = runTest {
        val emissions = cacheThenRemote(
            fromCache = { throw IllegalStateException("db locked") },
            fromRemote = { ApiResponse(code = 0, data = "fresh") },
        ).toList()

        assertEquals(2, emissions.size, "读缓存失败应当静默跳过缓存段")
        assertEquals("fresh", assertIs<ResultStatus.Success<String>>(emissions.last()).data)
    }
}
