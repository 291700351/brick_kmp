package io.github.lee.kmp.apps.brick

import android.app.Application
import io.github.lee.kmp.apps.brick.di.startBrickKoin
import org.koin.android.ext.koin.androidContext

/**
 * 依赖容器在 Android 上的启动点：**进程创建时一次**。
 *
 * 为什么必须在 `Application` 而不是 `MainActivity.setContent`：
 * - `Application.onCreate` 是整个进程只跑一次，Activity 旋转/重建不会重跑，
 *   `single` 的 HttpClient 才能真正"进程内唯一"，连接池不会被反复销毁；
 * - WorkManager、推送、ContentProvider 这些在 UI 之前就要用依赖的入口，只有这里跑得更早；
 * - 进程被系统杀掉后重建，容器自然跟着重建，状态不会错位。
 *
 * `androidContext()` 把 `Context` 注册进容器：以后 `brick_datastore` / `brick_db` 的
 * `createAndroidDataStore(context, ...)`、`androidDatabaseDirectory(context)` 直接 `get()` 就行，
 * 不用再往构造函数里一路传 Context。
 */
class BrickApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        startBrickKoin {
            androidContext(this@BrickApplication)
        }
    }
}
