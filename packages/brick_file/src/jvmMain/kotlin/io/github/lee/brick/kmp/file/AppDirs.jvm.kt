package io.github.lee.brick.kmp.file

import kotlinx.io.files.Path

/**
 * 桌面三平台（macOS / Linux / Windows）的目录，**按各自惯例放**，不再一律 `~/.<appName>`。
 *
 * | 平台 | files | cache |
 * |---|---|---|
 * | macOS | `~/Library/Application Support/<app>` | `~/Library/Caches/<app>` |
 * | Linux | `$XDG_DATA_HOME/<app>`（缺省 `~/.local/share/<app>`） | `$XDG_CACHE_HOME/<app>`（缺省 `~/.cache/<app>`） |
 * | Windows | `%APPDATA%\<app>` | `%LOCALAPPDATA%\<app>\cache` |
 *
 * 为什么值得按惯例：macOS 的备份工具、Linux 的备份/清理脚本、Windows 的漫游配置，
 * 都是按这些目录做取舍的。把用户数据塞进 `~/.app` 在 mac 上不进 Time Machine、
 * 在 Linux 上不属于 XDG 的 data 域，用户的备份策略会静默漏掉它。
 *
 * **老布局兼容**：如果 `~/.<appName>/files` 已经存在而新位置还没有，继续用老的，
 * 避免升级后"数据消失"。迁移就是 `mv` 一次，之后老目录不存在，自然走新路径。
 *
 * @param create 是否立即建出三个目录。默认 true；只想算路径时传 false。
 */
fun jvmAppDirs(appName: String, create: Boolean = true): AppDirs {
    require(appName.isNotBlank()) { "appName 不能为空" }

    val home = System.getProperty("user.home")
    val env = System.getenv()
    val os = System.getProperty("os.name").orEmpty().lowercase()

    val files: Path
    val cache: Path
    when {
        os.startsWith("mac") || os.startsWith("darwin") -> {
            files = Path(home, "Library", "Application Support", appName)
            cache = Path(home, "Library", "Caches", appName)
        }

        os.startsWith("windows") -> {
            // APPDATA 缺失只在畸形环境里；退回 home 下的默认位置而不是抛错
            val roaming = env["APPDATA"] ?: Path(home, "AppData", "Roaming").toString()
            val local = env["LOCALAPPDATA"] ?: Path(home, "AppData", "Local").toString()
            files = Path(roaming, appName)
            cache = Path(local, appName, "cache")
        }

        else -> {
            val dataHome = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() } ?: Path(home, ".local", "share").toString()
            val cacheHome = env["XDG_CACHE_HOME"]?.takeIf { it.isNotBlank() } ?: Path(home, ".cache").toString()
            files = Path(dataHome, appName)
            cache = Path(cacheHome, appName)
        }
    }

    // 临时文件放系统 tmp：跨平台语义一致，也不该进备份
    val temp = Path(System.getProperty("java.io.tmpdir"), appName)

    val legacyRoot = Path(home, ".$appName")
    val legacyFiles = Path(legacyRoot, "files")
    val dirs = if (legacyFiles.exists() && !files.exists()) {
        AppDirs(files = legacyFiles, cache = Path(legacyRoot, "cache"), temp = Path(legacyRoot, "temp"))
    } else {
        AppDirs(files = files, cache = cache, temp = temp)
    }

    return if (create) dirs.ensureExists() else dirs
}
