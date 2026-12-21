package io.github.lee.brick.kmp.secrets

/**
 * 敏感字符串的落盘契约。**只承诺"不把明文放在普通存储里"**，能做到什么程度取决于平台。
 *
 * | 平台 | 实现 | 保护边界 |
 * |---|---|---|
 * | Android | `AndroidSecretStore`：Keystore 里的 AES/GCM 密钥加密后存 SharedPreferences | 密钥不出 Keystore（支持的机型在 TEE / StrongBox 里），只有数据目录拷走解不开 |
 * | iOS | `KeychainSecretStore`：`kSecClassGenericPassword` | 由系统 keychain 管，`AfterFirstUnlock`（后台任务也能读） |
 * | JVM | `FileSecretStore`：`0600` 权限的 JSON 文件 | **只有文件权限 + 账户隔离**，同账户的进程能读；真隔离要自己接 macOS Keychain / Windows DPAPI |
 * | Web | 不提供实现 | 浏览器没有等价能力，`localStorage` 是明文，封装它只会给人"已加密"的错觉 |
 *
 * 接口是 `suspend`：Android 的实现每次读写都要过一遍 Keystore 加解密，将来换异步实现时
 * 业务代码不用改。
 *
 * 没有 `clear()`（`KeyValueStore` 有）：口令这类东西整段清空太危险，要删就逐个 `remove(key)`。
 *
 * **解不开时抛异常，不返回 null。** null 的含义必须是"没存过"，两者混在一起，
 * 上层会拿新口令去覆盖一个其实已经打不开的库，数据就真的没了。
 */
interface SecretStore {

    /** 没存过返回 null；存过但解不开（密钥被系统清掉之类）抛 [IllegalStateException]。 */
    suspend fun getString(key: String): String?

    suspend fun putString(key: String, value: String)

    /** 删不存在的 key 是幂等的，不抛。 */
    suspend fun remove(key: String)
}
