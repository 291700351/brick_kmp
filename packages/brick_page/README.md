# brick_page

一屏的骨架。**只拼装，不创建 VM、不管导航、不定布局。**

`brick_ui` 是组件（Button 级），这一层是页面级：把 `brick_ui` 的组件和 VM 的信号接起来，
让每个页面不用再抄同样六行 collect 和 when。

依赖：`brick_foundation` + `brick_ui` + `brick_vm`。依赖 `brick_vm` 只为了 `PageContent(vm)` 那个重载，
同名的 values 重载完全不碰 VM 类型。

## 三个东西

| 文件              | 解决什么                                                |
|-------------------|---------------------------------------------------------|
| `EventChannel.kt` | 一次性事件（Toast / 跳转 / 弹窗）。状态会重放，事件不能 |
| `PagingList.kt`   | 触底加载去重、底部加载态、"没有更多了"                  |
| `PageContent.kt`  | 顶部提示条 + 四态 + 下拉刷新，一次调用                  |

## 完整页面长这样

```kotlin
@Composable
fun OrderScreen(vm: OrderViewModel, onOpenDetail: (String) -> Unit) {
    OnEvents(vm.events) { event ->
        when (event) {
            is OrderEvent.OpenDetail -> onOpenDetail(event.id)
            is OrderEvent.Toast -> toast(event.text)
        }
    }
    PagingPage(vm) { order -> OrderRow(order) }
}
```

VM 侧现在只需要两个取数方法，分页状态机在 `PagingViewModel` 里：

```kotlin
class OrderViewModel(private val repo: OrderRepo) : PagingViewModel<Order>() {
    private val _events = EventChannel<OrderEvent>()
    val events: Flow<OrderEvent> = _events.events

    private var cursor: String? = null

    override suspend fun fetchFirst(): ResultStatus<List<Order>> {
        cursor = null                                   // 刷新必须重置游标
        return repo.page(cursor).also { cursor = it.cursorOrNull() }.mapData { it.items }
    }

    override suspend fun fetchNext(): ResultStatus<List<Order>> {
        val c = cursor ?: return ResultStatus.Empty      // 到底了
        return repo.page(c).also { cursor = it.cursorOrNull() }.mapData { it.items }
    }

    override fun keyOf(item: Order): Any = item.id

    override fun onCleared() = _events.close()
}
```

不是列表页就把 `PagingPage` 换成 `PageContent(vm)`，VM 换成 `RefreshViewModel`。

## 决策一：事件用 Channel，不用 SharedFlow

`MutableSharedFlow(replay = 0)` 在**没有订阅者时直接丢事件**，而且不报错。页面首帧还没起来时
VM 发出的"跳登录页"就这么消失了——这种 bug 只在慢设备上偶发，最难查。

`Channel(BUFFERED)` 会进缓冲区，订阅者来了再取。`receiveAsFlow` 是单消费者语义，
一个页面只挂一个 `OnEvents`；两个消费者会把事件劈成两半。

`send` 用 `trySend`：页面销毁后 `send` 会挂起甚至抛异常，事件本来就没人要了，
不该反过来把 VM 拖住，返回 `false` 就够了。

## 决策二：`LoadMoreState` 是独立类型，不塞进 `ResultStatus`

它定义在 `brick_foundation`（不在本模块）：`brick_vm` 的 `PagingViewModel` 要产出它，
`brick_page` 的 `PagingList` 要消费它，两边都得认识同一个类型，只有 foundation 能同时被两边依赖。

首屏的"有没有数据"和列表底部的"能不能再要一页"是两件事：

- 首屏失败 → 整屏错误页（`ResultStatus.Failure`）
- 第二页失败 → **列表照常显示**，只在底部给个重试（`LoadMoreState.Error`）

如果第二页失败也走 `ResultStatus.Failure`，前面已经翻的 20 条会被整屏错误页盖掉，
用户得从头再翻。所以这两个状态必须分开存。

## 决策三：不创建 VM，不管导航

`viewModel { }` 属于 App 的容器（DI、工厂、参数传递）。库一旦管创建，就得知道你的工厂、
scope、SavedStateHandle，`brick_page` 会立刻变成半个 DI 框架。

导航同理：库不认识路由表，跳转以 `onEvent` 回调交回 App。

## 分页的坑

**用 `PagingViewModel` 时下面这些都由基类处理了**（守卫、去重、到底、第二页失败保留列表）。
手写分页逻辑时才需要自己盯：

**触底会连发多次。** 滚动到底时可见项变更会连续触发，不加 `LoadMoreState.Idle` 守卫，
一次滚动能打出五六个请求。`PagingList` 内部已经守着，但你的 `onLoadMore` 必须**同步**
把状态切成 `Loading`，否则守卫形同虚设（异步切状态 = 中间有一段仍是 Idle）：

```kotlin
fun loadMore() {
    if (loadMore !is LoadMoreState.Idle) return
    loadMore = LoadMoreState.Loading          // 同步，先切状态
    launchSafe {
        when (val r = repo.next(cursor)) {
            is ResultStatus.Success -> {
                updateState { old -> /* 用 Page.append 合并，别直接 items + */ }
                cursor = r.data.nextCursor
                loadMore = if (r.data.hasMore) LoadMoreState.Idle else LoadMoreState.End
            }
            is ResultStatus.Failure -> loadMore = LoadMoreState.Error(r.error.msg)
            else -> loadMore = LoadMoreState.End
        }
    }
}
```

**一页填不满屏幕时不会产生滚动事件**，靠 `(末位下标, 总数)` 的 pair 变化重新评估接第二页，
所以 `snapshotFlow` 里必须带着 `totalItemsCount`，只用 `shouldLoad: Boolean` 会卡在第一页。

**`key` 一定要传稳定 id。** 不传的话中途插入会导致整列表位移、图片重新加载。

## 验证

```bash
./gradlew :brick_page:jvmTest :brick_page:compileKotlinJs :brick_page:compileKotlinWasmJs
```

`EventChannelTest` 5 个用例：无订阅者时缓冲、顺序与重复保留、单次消费、关闭后 `send` 返回 false、
关闭后仍能排空缓冲。

`PagingList` / `PageContent` / `PagingPage` 依赖 Compose 布局与 Snapshot，无显示环境验不出来，需本机跑。
它们背后的状态机由 `brick_vm` 的 `PagingViewModelTest`（10 个用例）覆盖。
