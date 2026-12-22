# brick_file

平台目录 + 文件读写。一份 common 代码跑完 Android / iOS / 桌面，不用为每端写 `actual`。

**它解决的是"同一件事写了五遍"**：`brick_db`（三端一套）、`brick_datastore`（两端一层）、
`brick_secrets`（两端一层）、`brick_storage` 的 `FileStore` 各自手写了"取平台目录 + mkdirs"，
`brick_network` 的下载干脆没有落盘实现（只给 `sink` 回调）。这些平台差异完全相同。

## 文件构成

| 文件                  | 内容                                                                  |
|-----------------------|-----------------------------------------------------------------------|
| `AppDirs.kt`          | `files` / `cache` / `temp` 三个目录 + 拼路径的 `file` / `cacheFile` / `tempFile` |
| `Files.kt`            | 原子写、读、递归大小、递归删、缓存清空、`openSink`（给下载落盘）        |
| `AppDirs.android.kt`  | `androidAppDirs(context)`：`filesDir` / `cacheDir` / `cacheDir/tmp`      |
| `AppDirs.ios.kt`      | `iosAppDirs()`：Application Support / Caches / `NSTemporaryDirectory()`   |
| `AppDirs.jvm.kt`      | `jvmAppDirs("brick")`：按 OS 惯例（见下）                                 |

实现基于 `kotlinx-io` 的 `SystemFileSystem`（`brick_foundation` 已经在用它拿跨平台 `IOException`），
所以 common 里就能写完，不需要 `expect/actual`。

## 用法

```kotlin
val dirs = androidAppDirs(context)          // 或 iosAppDirs() / jvmAppDirs("brick")

// 落盘一律原子写：先写 .tmp，再 rename
dirs.file("settings.json").writeAtomically(json)

// 加密库放 files，缓存放 cache
openBrickDatabase(dir = dirs.file("db"))
dirs.cacheFile("img", "a.png").writeAtomically(bytes)

// 下载落盘（配合 brick_network 的 download）
dirs.file("pkg.bin").openSink().use { out ->
    client.download(url, sink = { buf, len -> out.write(buf, 0, len) })
}

// 缓存设置页
val used = dirs.cacheSize()
dirs.clearCache()
```

## 三个刻意的决定

- **`files` / `cache` / `temp` 必须分开**。放错目录是真实事故：加密库放 `cache`，系统清缓存后
  用户的库就"消失"；可再生的缓存放 `files`，存储会一路涨到卸载。iOS 上 `files` 映射到
  Application Support 而不是 Documents——后者会被 iCloud 备份，用户还能在"文件"App 里删掉。

桌面（`AppDirs.jvm.kt`）**按各平台惯例**，不是一律 `~/.app`：

| 平台 | files | cache |
|---|---|---|
| macOS | `~/Library/Application Support/<app>` | `~/Library/Caches/<app>` |
| Linux | `$XDG_DATA_HOME/<app>`（缺省 `~/.local/share/<app>`） | `$XDG_CACHE_HOME/<app>`（缺省 `~/.cache/<app>`） |
| Windows | `%APPDATA%\<app>` | `%LOCALAPPDATA%\<app>\cache` |

理由不是洁癖：macOS 的 Time Machine、Linux 的备份/清理脚本、Windows 的漫游配置都按这些目录做取舍，
把用户数据塞进 `~/.app` 会被备份策略静默漏掉。`~/.<app>/files` 已存在的旧布局会自动继续使用，
升级不会"数据消失"。
- **写文件一律 `writeAtomically`**。直接 `sink(path)` 写到一半被杀进程，留下的是半截文件：
  JSON 解析失败、加密库打不开。`atomicMove` 在同一文件系统内是 rename，要么旧内容要么新内容。
  只有流式下载这种"大文件、允许重来"的场景才用 `openSink`。
- **`clearCache` 只清内容、保留根目录**。连根删掉的话，正在写的下载会拿到"目录不存在"。

## 边界

- **web 不提供实现**（和 `brick_secrets` 一样）：浏览器的 `FileSystem` 在内存里，刷新就没了。
  需要持久化就用 `brick_storage` 的 `LocalStorageStore`，并清楚它是明文。
- `readBytesOrNull()` 返回 `null` 只表示"文件不存在"；读失败（权限、损坏）照常抛——两者混在一起，
  上层会把"读不出来"当成"没有"，然后拿默认值覆盖掉用户数据。
- 不封装文件选择器、分享、`ContentResolver`：那些是系统 UI/权限，跨端差异大到只会做成两套 API 强行统一。

## 测试

```bash
./gradlew :brick_file:jvmTest
```

9 个用例：`jvmAppDirs` 的落点与三个目录、拼路径、原子写可读回且不留 `.tmp`、
自动建父目录、不存在返回 `null`、递归大小、`clearCache` 保留根、递归删除、`openSink` 追加写。
