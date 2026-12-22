package io.github.lee.kmp.apps.baby.feature.track.data

import android.content.Context
import io.github.lee.brick.kmp.db.androidDatabaseDirectory
import org.koin.mp.KoinPlatformTools

/**
 * Android：应用私有目录下的 `databases/`。
 *
 * `Context` 由宿主在 `startKoin { androidContext(this) }` 里注册过，所以这里能直接取——
 * 前提是这个函数只在容器启动之后调用（[BabyDatabase] 本身就是懒打开，天然满足）。
 */
internal actual fun databaseDirectory(): String {
    val context: Context = KoinPlatformTools.defaultContext().get().get()
    return androidDatabaseDirectory(context)
}
