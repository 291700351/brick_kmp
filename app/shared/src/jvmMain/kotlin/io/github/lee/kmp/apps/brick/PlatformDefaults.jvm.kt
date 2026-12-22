package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.config.BuildInfo
import io.github.lee.brick.kmp.file.jvmAppDirs
import io.github.lee.brick.kmp.secrets.FileSecretStore
import java.io.File

/**
 * 桌面：secrets 落在 `~/.brick-demo/secrets/`（目录 0700、文件 0600，由 `FileSecretStore` 保证）。
 *
 * 版本号没有"安装包"可查，桌面端恒为 demo 版本；正式发给用户的桌面版应该从
 * jpackage 生成的 manifest 里读，那是 App 自己的构建脚本该干的事，不属于这个 shared 模块。
 */
actual fun platformDefaults(): PlatformDefaults {
    val dirs = jvmAppDirs("brick-demo")
    return PlatformDefaults(
        secretStore = FileSecretStore(directory = File(dirs.files.toString()), namespace = "brick-demo"),
        buildInfo = BuildInfo(versionName = "0.1.0-demo", versionCode = 1L, isDebug = true),
        // ~/.brick-demo/cache，与 secrets 同一个 AppDirs（brick_file 的三件套）
        cacheDir = dirs.cache.toString(),
    )
}
