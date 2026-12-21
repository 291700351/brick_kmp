package io.github.lee.brick.kmp.file

import kotlinx.io.files.Path

/**
 * 三个目录，一个 App 只需要这三个。
 *
 * | 目录 | 用途 | 会被系统清理吗 |
 * |------|------|----------------|
 * | [files] | 数据库、token、用户生成的内容 | 不会（卸载才删） |
 * | [cache] | 可再生的缓存（图片、接口响应） | 会（空间不足时） |
 * | [temp] | 一次性临时文件，随时可能没 | 会 |
 *
 * **放错目录是真实事故**：把加密库放 `cache`，系统清缓存后用户的库就"消失"了；
 * 把可再生的缓存放 `files`，用户的存储会一路涨到卸载。
 *
 * 各端怎么造：`androidAppDirs(context)` / `iosAppDirs()` / `jvmAppDirs("brick")`。
 * 构造参数本来就不同（Android 要 Context，桌面要 app 名），所以**没有** `expect` 一个统一工厂，
 * 免得假装三端能用同一个签名。
 */
class AppDirs(
    val files: Path,
    val cache: Path,
    val temp: Path,
) {

    /** `files` 下的文件，父目录不存在会自动建。 */
    fun file(vararg segments: String): Path = Path(files, *segments)

    /** `cache` 下的文件。 */
    fun cacheFile(vararg segments: String): Path = Path(cache, *segments)

    /** `temp` 下的文件，名字带随机后缀更稳妥（同进程并发时容易撞名）。 */
    fun tempFile(name: String): Path = Path(temp, name)

    /** 三个根目录都建出来（平台工厂已经调用过；自己 `new` 的 AppDirs 记得调）。 */
    fun ensureExists(): AppDirs = apply {
        files.ensureDirectory()
        cache.ensureDirectory()
        temp.ensureDirectory()
    }

    override fun toString(): String = "AppDirs(files=$files, cache=$cache, temp=$temp)"
}
