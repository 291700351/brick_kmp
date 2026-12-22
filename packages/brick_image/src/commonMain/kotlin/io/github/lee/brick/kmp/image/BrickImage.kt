package io.github.lee.brick.kmp.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import io.ktor.client.HttpClient

/**
 * 在最外层装一次图片加载器，作用域内的 [BrickImage] 都用它。
 *
 * 走 `SingletonImageLoader` 而不是 CompositionLocal：图片加载器要跨页面、跨重组存活，
 * 每次进页面重建会把内存缓存和进行中的请求全丢掉。`setSafe` 只会设一次，重复调用不覆盖——
 * 所以放在 `App()` 最外层、`remember` 住即可。
 *
 * ```kotlin
 * BrickImageProvider(
 *     config = BrickImageConfig(cacheDir = appDirs.cache.toString()),
 *     httpClient = createHttpClient(),     // 和接口共用同一个 Ktor 客户端
 * ) { AppNavHost() }
 * ```
 */
@Composable
fun BrickImageProvider(
    config: BrickImageConfig,
    httpClient: HttpClient? = null,
    content: @Composable () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    remember(platformContext, config, httpClient) {
        SingletonImageLoader.setSafe { context ->
            createBrickImageLoader(context, config, httpClient)
        }
    }
    content()
}

/**
 * 一张网络/本地图片。**只做三件事**：占位、失败、圆角裁切；其余全交给 Coil。
 *
 * 为什么不用 `SubcomposeAsyncImage` 一把梭：它会给每张图开一层 subcomposition，
 * 列表里几十张图的代价很实在。没传 [loading] / [error] 槽位时走普通 `AsyncImage`，
 * 传了才降级到 subcompose 版本。
 *
 * ```kotlin
 * BrickImage(
 *     model = url,
 *     contentDescription = "封面",
 *     modifier = Modifier.size(72.dp),
 *     clip = CircleShape,
 *     loading = { Box(Modifier.fillMaxSize().background(BrickTheme.colors.surfaceVariant)) },
 * )
 * ```
 */
@Composable
fun BrickImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    clip: Shape? = null,
    loading: (@Composable () -> Unit)? = null,
    error: (@Composable () -> Unit)? = null,
) {
    val shaped = if (clip == null) modifier else modifier.clip(clip)
    if (loading == null && error == null) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = shaped,
            contentScale = contentScale,
            alignment = alignment,
        )
    } else {
        SubcomposeAsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = shaped,
            contentScale = contentScale,
            alignment = alignment,
            loading = { loading?.invoke() },
            error = { error?.invoke() },
        )
    }
}
