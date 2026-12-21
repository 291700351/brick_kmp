# brick_secrets

敏感字符串（数据库口令、token、设备标识）的落盘层。

**只承诺"不是明文躺在普通存储里"，各平台能做到的边界写在这里，不做假封装。**
`brick_db` 的 SQLCipher 口令就存这里——`DatabasePassphrases.random()` 只管生成，存不住等于没加密。

## 文件构成

| 文件                        | 内容                                                                    |
|-----------------------------|-------------------------------------------------------------------------|
| `SecretStore.kt`            | 接口：`getString` / `putString` / `remove`，全 `suspend`，**没有 `clear()`** |
| `AndroidSecretStore.kt`     | Keystore 里 AES-256/GCM 的 key 加密，`iv:密文`（base64）存 SharedPreferences |
| `KeychainSecretStore.kt`    | iOS Keychain，`kSecClassGenericPassword` + `AfterFirstUnlock`             |
| `FileSecretStore.kt`        | JVM：一个 namespace 一个 `0600` 的 JSON 文件，**不加密，也不假装加密**     |
| Web                         | 没有实现，见下面"为什么 web 不做"                                         |

平台实现由 App 自己构造（都要平台参数，没法在 common 里 `expect` 一个统一工厂），
和 `brick_storage` 的 `KeyValueStore` 是一套约定。

## 用法

```kotlin
val secrets: SecretStore = AndroidSecretStore(context, namespace = "brick")   // 或 KeychainSecretStore() / FileSecretStore(dir)

// 口令：第一次生成并落盘，之后每端都从 SecretStore 读
val passphrase = secrets.getString("db.passphrase")
    ?: DatabasePassphrases.random().also { secrets.putString("db.passphrase", it) }

val db = openBrickDatabase(
    directory = androidDatabaseDirectory(context),
    config = BrickDatabaseConfig("brick.db", passphrase),
)
```

## 平台边界（重要）

| 平台    | 密钥在哪                    | 能防住什么                                                  | 防不住什么                                   |
|---------|-----------------------------|-------------------------------------------------------------|----------------------------------------------|
| Android | Keystore（TEE / StrongBox） | 数据目录被 `adb backup` / root 拷走，没有密钥解不开           | 拿到已解锁手机并跑起本 App 的人（那是 App 自己的权限） |
| iOS     | 系统 Keychain               | 同上；`AfterFirstUnlock` 让后台任务也能读                     | 越狱设备上的 keychain dump                   |
| JVM     | **没有密钥库**，文件 `0600` | 其他账户、其他用户看不到                                      | 同账户的任何进程；root 直接读                 |

所以 JVM 那份在 README 里就叫"文件权限"，不叫加密。真要隔离只能自己接 macOS Keychain / Windows DPAPI，
那是应用层的事——塞进这个库只会让人以为已经安全了。

## 语义约定

**`null` 只表示"没存过"。** 存过但解不开（Android 的 Keystore 密钥在"清除锁屏凭证 / 换机恢复"后会失效）
直接抛 `IllegalStateException`。两者混在一起，上层就会拿新口令去覆盖一个其实已经打不开的库，
数据才是真的丢。抛出后正确做法是提示用户本地数据不可用、重建库。

`remove` 删不存在的 key 幂等，不抛。

没有 `clear()`：口令这类东西整段清空太危险，要删就逐个 `remove(key)`——`KeyValueStore` 有 `clear()`，
这里刻意不给。

## 为什么 web 不做

浏览器没有等价能力：`localStorage` / IndexedDB 都是明文，封装一层顶多是"看起来像安全的"。
web 端要么别存口令（本地库用明文），要么让后端下发短期 token。给它写个假实现是最坏的选择。

## 测试

```bash
./gradlew :brick_secrets:jvmTest
```

3 个用例：存/取/删（含覆盖写）、namespace 之间互不可见、写出来的文件权限是 `0600`。
Android 与 iOS 的实现没有单测——它们依赖真实 Keystore / Keychain，只能在设备上验。
