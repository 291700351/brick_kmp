package io.github.lee.kmp.apps.notes

import android.app.Application
import io.github.lee.kmp.apps.notes.di.startBrickKoin
import org.koin.android.ext.koin.androidContext

/**
 * 依赖容器在 Android 上的启动点：**进程创建时一次**。
 *
 * 为什么在 `Application` 而不是 `MainActivity.setContent`：
 * - `Application.onCreate` 整个进程只跑一次，旋转/重建不会重跑，`single` 的 HttpClient
 *   才能真正"进程内唯一"，连接池不会被反复销毁；
 * - WorkManager、推送、ContentProvider 这些在 UI 之前就要用依赖的入口，只有这里跑得更早。
 */
class AppApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        startBrickKoin {
            // 把 Context 注册进容器，平台存储工厂就能直接 get<Context>()
            androidContext(this@AppApplication)
        }
    }
}
