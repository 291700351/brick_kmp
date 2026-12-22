package io.github.lee.brick.kmp.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.ktor.client.HttpClient

/**
 * 图片加载配置。
 *
 * [cacheDir] 是**磁盘缓存目录的绝对路径**，不是 `kotlinx.io.Path` 也不是 `okio.Path`：
 * 公共 API 里塞任何一个文件库的类型，都会把那个库钉进所有宿主的 classpath。
 * 调用方传 `appDirs.cache.toString()`（`brick_file` 的三件套）即可。
 *
 * 浏览器没有可写文件系统，web 目标传 `null`（只有内存缓存，刷新页面即失效）。
 */
data class BrickImageConfig(
    /** 磁盘缓存目录；`null` = 不做磁盘缓存（web 只能这样）。 */
    val cacheDir: String? = null,
    /** 磁盘缓存上限。图片是"可再生"数据，256MB 足够日常列表 + 详情页来回切。 */
    val maxDiskCacheBytes: Long = 256L * 1024 * 1024,
    /** 内存缓存占可用堆的比例。Coil 官方默认 25%，这里沿用。 */
    val memoryCachePercent: Double = 0.25,
    /** 淡入时长（毫秒）。0 = 不淡入：列表快速滚动时淡入反而显得卡。 */
    val crossfadeMillis: Int = 0,
)

/**
 * 造一个 `ImageLoader`。
 *
 * [httpClient] 不是可选项的装饰：Coil 3 默认**不带**任何网络能力，网络图必须装 fetcher。
 * 传 `brick_network` 的 `createHttpClient()` 进来，图片请求就和接口请求走同一套引擎、
 * 同一套超时/代理/证书策略——否则会出现"接口能过、图片 403"这种最难查的差异
 * （Android 的 OkHttp 与 iOS 的 Darwin 在证书、代理上行为并不一致）。
 *
 * 传 `null` 表示只加载本地文件/资源（离线场景、纯本地图片的 App 用得上）。
 */
fun createBrickImageLoader(
    context: PlatformContext,
    config: BrickImageConfig = BrickImageConfig(),
    httpClient: HttpClient? = null,
): ImageLoader = ImageLoader.Builder(context)
    .apply {
        if (httpClient != null) {
            components { add(KtorNetworkFetcherFactory(httpClient = { httpClient })) }
        }
        memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, config.memoryCachePercent)
                .build()
        }
        config.cacheDir?.let { dir ->
            // web 的 actual 返回 null（浏览器没有可写文件系统），这里天然降级成纯内存缓存
            brickDiskCache(dir, config.maxDiskCacheBytes)?.let { cache -> diskCache { cache } }
        }
        if (config.crossfadeMillis > 0) crossfade(config.crossfadeMillis)
    }
    .build()

/**
 * 各平台的磁盘缓存。
 *
 * 为什么要 expect：`okio.FileSystem.SYSTEM` 在 js / wasmJs 上不存在，写在一个文件里 web 直接编不过。
 * 抽出来之后，web 的两个 actual 就一行 `null`，语义也清楚：浏览器只有内存缓存。
 */
internal expect fun brickDiskCache(directory: String, maxBytes: Long): DiskCache?
