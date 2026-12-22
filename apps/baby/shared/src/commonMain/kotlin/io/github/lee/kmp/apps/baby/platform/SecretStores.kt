package io.github.lee.kmp.apps.baby.platform

import io.github.lee.brick.kmp.secrets.SecretStore

/**
 * 各平台的敏感值存储：**库口令、设备标识放这里**。
 *
 * 为什么它必须是平台实现：Android 走 Keystore（AES 包裹的文件）、iOS 走 Keychain、
 * 桌面没有 OS 密钥库（只能 0600 文件 + 账户隔离）。写在 common 里等于把口令和库放一起，
 * 那加密就白做了。
 */
expect fun platformSecretStore(): SecretStore
