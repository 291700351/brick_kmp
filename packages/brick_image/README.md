# brick_image

图片加载。一份 common 代码跑完 Android / iOS / 桌面 / Web，宿主只写一行。

**它解决的是"每张网络图都在重复同一套决定"**：占位图长什么样、加载失败显示什么、要不要磁盘缓存、
缓存放哪个目录、要不要圆角、请求走哪个 HTTP 客户端。这些问题每个页面都要答一遍，答案还往往不一致：
接口走 `brick_network` 的客户端（带超时、代理、证书策略），图片却走 Coil 自带的另一套网络栈，
于是出现"接口通、图片 403"这种最难查的差异。

## 设计边界

| 做                                            | 不做                                                        |
|-----------------------------------------------|-------------------------------------------------------------|
| 装配 `ImageLoader`（缓存 + 网络 fetcher）      | 自研图片加载器 / 自研内存缓存                                |
| `BrickImage` 薄封装（占位、失败、圆角裁切）    | 封装 `Modifier` 之上的布局语义（那是 `brick_ui` 和页面的事） |
| 把 Ktor 的 `HttpClient` 交给 Coil 当 fetcher   | 替宿主决定超时 / 重试 / 拦截器                              |

解析、解码、内存缓存、磁盘缓存策略全部交给 Coil 3，本模块只负责"接进已有的工程约定"。

## 用法

最外层装一次，里面所有 `BrickImage` 都复用它：

```kotlin
// App() 里，AppNavHost 之上
BrickImageProvider(
    config = BrickImageConfig(
        // 目录来自 brick_file 的三件套：cache 会被系统清理，正合"可再生"语义
        cacheDir = appDirs.cache.toString(),
        crossfadeMillis = 150,
    ),
    httpClient = createHttpClient(),          // 和接口共用同一个 Ktor 客户端
) {
    AppNavHost()
}
```

页面里：

```kotlin
BrickImage(
    model = item.coverUrl,
    contentDescription = item.title,
    modifier = Modifier.size(72.dp),
    clip = RoundedCornerShape(8.dp),
    loading = { Box(Modifier.fillMaxSize().background(BrickTheme.colors.surfaceVariant)) },
    error = { Icon(Icons.Default.BrokenImage, contentDescription = null) },
)
```

Koin 里装配 loader（不进 Compose 树、也不需要 `BrickImageProvider` 的场景）：

```kotlin
single { createBrickImageLoader(get(), config = imageConfig, httpClient = get()) }
single { imageConfig }   // PlatformContext 可以从 LocalPlatformContext 拿，也可以自己包一层
```

## 几个刻意的决定

- **`cacheDir` 是 `String`**：公共 API 里不放 `okio.Path` 也不放 `kotlinx.io.Path`，否则等于
  把一个文件库钉进所有宿主的 classpath。传 `appDirs.cache.toString()` 就行。
- **web 没有磁盘缓存**：浏览器里没有 okio 的 `FileSystem`，`brickDiskCache` 的 js/wasmJs actual
  直接返回 `null`，自动降级成纯内存缓存（刷新页面即失效）。这是浏览器的物理事实，不是没做。
- **没传 `loading` / `error` 槽位时走普通 `AsyncImage`**：`SubcomposeAsyncImage` 会给每张图开一层
  subcomposition，列表里几十张图的代价很实在；只有真要画占位/失败态时才降级过去。
- **`httpClient` 传 `null` 是合法用法**：表示只加载本地文件与资源（离线 App、内置图），
  Coil 默认不带任何网络能力，这样就真的不会有网络请求。
