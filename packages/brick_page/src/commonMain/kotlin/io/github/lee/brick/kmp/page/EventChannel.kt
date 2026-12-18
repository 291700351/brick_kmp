package io.github.lee.brick.kmp.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * 一次性事件通道：Toast、跳转、关闭弹窗、滚动到顶部这类"发生过一次就完了"的动作。
 *
 * 为什么不用 `MutableSharedFlow(replay = 0)`：没有订阅者时它**直接丢掉**事件。
 * 页面还没起来（首帧前）VM 就 `send` 的"跳登录页"会凭空消失，且不报错。
 * [Channel] 会进缓冲区，订阅者来了再取。
 *
 * 为什么不用 `ResultStatus` 表达：状态是"当前是什么"，事件是"刚刚发生了什么"。
 * 用状态承载事件，重组就会重放——每转一次屏跳一次详情页。
 *
 * ```kotlin
 * class OrderViewModel : RefreshViewModel<OrderList>() {
 *     private val _events = EventChannel<OrderEvent>()
 *     val events: Flow<OrderEvent> = _events.events
 *     fun submit() = launchSafe { _events.send(OrderEvent.Toast("已提交")) }
 * }
 * ```
 *
 * 注意：`receiveAsFlow` 是**单消费者**语义。两个界面同时收同一个 channel 会把事件劈成两半，
 * 一个 page 只挂一个 [OnEvents]。
 */
class EventChannel<E> {

    // BUFFERED(64)：突发批量事件不丢，又不至于像 UNLIMITED 那样在无人消费时无限堆积
    private val channel = Channel<E>(capacity = Channel.BUFFERED)

    /** 给 UI 收的流。 */
    val events: Flow<E> = channel.receiveAsFlow()

    /**
     * 发送一条事件。
     *
     * @return false 表示通道已关闭。用 [Channel.trySend] 而不是 suspend 的 `send`：
     *   页面已销毁时 `send` 会挂起或抛异常，事件本就没人要了，不该反过来拖住 VM。
     */
    fun send(event: E): Boolean = channel.trySend(event).isSuccess

    /** VM 的 `onCleared` 里调，避免订阅方永远等不到结束。 */
    fun close() {
        channel.close()
    }
}

/**
 * 收集一次性事件。
 *
 * [block] 包了 [rememberUpdatedState]：重组换了新的 lambda 不会重启收集（[LaunchedEffect] 的 key 只有
 * [events] 和 [key]），但仍然执行最新的那份，避免闭包捕获到过期的 state。
 *
 * @param key 需要"重新挂载监听"时改它（比如切了会话要换一套处理逻辑），一般不用传。
 */
@Composable
fun <E> OnEvents(
    events: Flow<E>,
    key: Any? = Unit,
    block: (E) -> Unit,
) {
    val currentBlock by rememberUpdatedState(block)
    LaunchedEffect(events, key) {
        events.collect { currentBlock(it) }
    }
}
