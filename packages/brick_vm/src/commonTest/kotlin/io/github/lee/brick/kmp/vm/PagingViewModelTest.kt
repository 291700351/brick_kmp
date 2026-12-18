package io.github.lee.brick.kmp.vm

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.foundation.LoadMoreState
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.foundation.data
import io.github.lee.brick.kmp.foundation.warningOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PagingViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** 队首是首屏，之后依次是每次 fetchNext 的返回；队列空了就到底。 */
    private class FakeVm : PagingViewModel<Int>() {
        var first: ResultStatus<List<Int>> = ResultStatus.Success(emptyList())
        val pages = ArrayDeque<ResultStatus<List<Int>>>()
        var firstCalls = 0
        var nextCalls = 0

        override suspend fun fetchFirst(): ResultStatus<List<Int>> {
            firstCalls++
            return first
        }

        override suspend fun fetchNext(): ResultStatus<List<Int>> {
            nextCalls++
            return pages.removeFirstOrNull() ?: ResultStatus.Empty
        }

        override fun keyOf(item: Int): Any = item

        fun patch(transform: (ResultStatus<List<Int>>) -> ResultStatus<List<Int>>) = updateState(transform)
    }

    @Test
    fun `load goes loading then success`() = runTest(dispatcher) {
        val vm = FakeVm().apply { first = ResultStatus.Success(listOf(1, 2)) }

        vm.load()
        assertTrue(vm.state.value is ResultStatus.Loading, "首屏必须先 Loading，否则会闪上一页的旧数据")

        advanceUntilIdle()
        assertEquals(listOf(1, 2), vm.state.value.data)
        assertEquals(LoadMoreState.Idle, vm.loadMore.value)
    }

    @Test
    fun `loadMore appends and returns to idle`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1))
            pages.addLast(ResultStatus.Success(listOf(2, 3)))
        }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        assertEquals(LoadMoreState.Loading, vm.loadMore.value, "必须同步切 Loading，否则触底会连发")
        assertTrue(vm.loadMore.value is LoadMoreState.Loading)

        advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), vm.state.value.data)
        assertTrue(vm.loadMore.value is LoadMoreState.Idle)
    }

    /** 触底回调在一次滚动里会连发多次；守卫必须在同步路径上。 */
    @Test
    fun `loadMore is ignored while already loading`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1))
            pages.addLast(ResultStatus.Success(listOf(2)))
        }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        vm.loadMore()
        vm.loadMore()
        advanceUntilIdle()

        assertEquals(1, vm.nextCalls)
    }

    @Test
    fun `empty means no more pages`() = runTest(dispatcher) {
        val vm = FakeVm().apply { first = ResultStatus.Success(listOf(1)) }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()

        assertTrue(vm.loadMore.value is LoadMoreState.End)
        assertEquals(listOf(1), vm.state.value.data)
    }

    /** 第二页失败绝不能盖掉已加载的列表，只在底部报错。 */
    @Test
    fun `loadMore failure keeps list and shows error`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1, 2))
            pages.addLast(ResultStatus.Failure(AppException(code = -500, msg = "服务器开小差")))
        }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2), vm.state.value.data)
        assertEquals("服务器开小差", (vm.loadMore.value as LoadMoreState.Error).message)
    }

    @Test
    fun `duplicate keys are filtered out`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1, 2))
            pages.addLast(ResultStatus.Success(listOf(2, 3)))
        }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()

        assertEquals(listOf(1, 2, 3), vm.state.value.data)
    }

    /** 服务端游标错位、同一页反复回来时不能无限请求。 */
    @Test
    fun `all duplicate page stops paging`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1, 2))
            pages.addLast(ResultStatus.Success(listOf(1, 2)))
        }
        vm.load()
        advanceUntilIdle()

        vm.loadMore()
        advanceUntilIdle()

        assertTrue(vm.loadMore.value is LoadMoreState.End)
        assertEquals(listOf(1, 2), vm.state.value.data)
    }

    @Test
    fun `refresh failure keeps data and attaches warning`() = runTest(dispatcher) {
        val vm = FakeVm().apply { first = ResultStatus.Success(listOf(1)) }
        vm.load()
        advanceUntilIdle()

        val err = AppException(code = -401, msg = "登录已过期")
        vm.first = ResultStatus.Failure(err)
        vm.refresh()
        advanceUntilIdle()

        assertEquals(listOf(1), vm.state.value.data)
        assertEquals(err, vm.state.value.warningOrNull)
    }

    @Test
    fun `refresh resets load more state`() = runTest(dispatcher) {
        val vm = FakeVm().apply {
            first = ResultStatus.Success(listOf(1))
            pages.addLast(ResultStatus.Success(listOf(2)))
        }
        vm.load()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()

        vm.refresh()
        advanceUntilIdle()

        assertTrue(vm.loadMore.value is LoadMoreState.Idle, "刷新回到第一页，底部必须复位，否则新一页永远加载不出来")
    }

    @Test
    fun `dismissWarning clears banner but keeps data`() = runTest(dispatcher) {
        val vm = FakeVm()
        vm.patch { ResultStatus.Success(listOf(9), warning = AppException(code = -500, msg = "刷新失败")) }

        vm.dismissWarning()

        assertEquals(listOf(9), vm.state.value.data)
        assertEquals(null, vm.state.value.warningOrNull)
    }
}
