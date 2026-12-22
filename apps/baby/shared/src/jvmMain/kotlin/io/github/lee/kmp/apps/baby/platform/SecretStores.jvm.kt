package io.github.lee.kmp.apps.baby.platform

import io.github.lee.brick.kmp.file.jvmAppDirs
import io.github.lee.brick.kmp.secrets.FileSecretStore
import io.github.lee.brick.kmp.secrets.SecretStore
import java.io.File

/**
 * 桌面：`~/.baby/secrets/baby.json`，目录 0700 / 文件 0600。
 *
 * 说清楚：桌面**没有** OS 级密钥库，这个文件只是靠文件权限保护。真隔离要接
 * macOS Keychain / Windows DPAPI，v1 不做——但代码里不假装它是安全的。
 */
actual fun platformSecretStore(): SecretStore {
    val dirs = jvmAppDirs("baby")
    return FileSecretStore(directory = File(dirs.files.toString()), namespace = "baby")
}
