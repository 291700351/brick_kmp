package io.github.lee.brick.kmp.vm

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.data
import io.github.lee.brick.kmp.foundation.error
import io.github.lee.brick.kmp.foundation.isFailure
import io.github.lee.brick.kmp.foundation.isLoading
import io.github.lee.brick.kmp.foundation.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private class FakeVm(
        private val queue: MutableList<ResultStatus<String>>,
    ) : RefreshViewModel<String>() {
        var calls = 0
        override suspend fun fetch(): ResultStatus<String> {
            calls++
            return if (queue.size > 1) queue.removeAt(0) else queue.first()
        }

        fun feed(flow: kotlinx.coroutines.flow.Flow<ResultStatus<String>>) = collectFrom(flow)
        fun patch(t: (ResultStatus<String>) -> ResultStatus<String>) = updateState(t)
    }

    @Test
    fun `load emits loading then success`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Success("a")))
        assertTrue(vm.state.value.isLoading)

        vm.load()
        advanceUntilIdle()

        assertEquals("a", vm.state.value.data)
        assertEquals(1, vm.calls)
    }

    @Test
    fun `refresh keeps previous data visible while fetching`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Success("a")))
        vm.load()
        advanceUntilIdle()

        vm.refresh()
        // 还没跑协程体：数据仍是旧的，不会回到 Loading
        assertEquals("a", vm.state.value.data)
        advanceUntilIdle()
        assertEquals("a", vm.state.value.data)
        assertFalse(vm.refreshing.value)
    }

    @Test
    fun `refresh failure keeps data and attaches warning`() = runTest(dispatcher) {
        val vm = FakeVm(
            mutableListOf(
                ResultStatus.Success("old"),
                ResultStatus.Failure(AppException(-500, "boom")),
            ),
        )
        vm.load()
        advanceUntilIdle()

        vm.refresh()
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue(s.isSuccess)
        assertEquals("old", s.data)
        assertEquals("boom", (s as ResultStatus.Success).warning?.msg)
    }

    @Test
    fun `refresh failure with empty state surfaces failure`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Failure(AppException(-500, "boom"))))
        vm.load()
        advanceUntilIdle()

        vm.refresh()
        advanceUntilIdle()

        assertTrue(vm.state.value.isFailure)
    }

    @Test
    fun `load cancels previous in-flight request`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Success("a")))
        vm.load()
        vm.load()
        advanceUntilIdle()
        assertEquals(1, vm.calls)
    }

    @Test
    fun `collectFrom mirrors repo flow`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Success("x")))
        vm.feed(
            flowOf(
                ResultStatus.Loading,
                ResultStatus.Success("cache"),
                ResultStatus.Success("remote"),
            ),
        )
        advanceUntilIdle()
        assertEquals("remote", vm.state.value.data)
    }

    @Test
    fun `updateState supports optimistic local edit`() = runTest(dispatcher) {
        val vm = FakeVm(mutableListOf(ResultStatus.Success("a")))
        vm.load()
        advanceUntilIdle()
        vm.patch { ResultStatus.Success(it.data!! + "!") }
        assertEquals("a!", vm.state.value.data)
    }
}
