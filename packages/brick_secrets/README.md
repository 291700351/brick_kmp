# brick_secrets

敏感字符串（数据库口令、token、设备标识）的落盘层。

**只承诺"不是明文躺在普通存储里"，各平台能做到的边界写在这里，不做假封装。**
`brick_db` 的 SQLCipher 口令就存这里——`DatabasePassphrases.random()` 只管生成，存不住等于没加密。

## 文件构成

| 文件                        | 内容                                                                    |
|-----------------------------|-------------------------------------------------------------------------|
| `SecretStore.kt`            | 接口：`getString` / `putString` / `remove`，全 `suspend`，**没有 `clear()`** |
| `AndroidSecretStore.kt`     | DataStore（`filesDir/secrets/<namespace>.bin`），**整个文件**用 Keystore 的 AES-256/GCM 加密：`iv(12) + 密文` |
| `KeychainSecretStore.kt`    | iOS Keychain，`kSecClassGenericPassword` + `AfterFirstUnlock`             |
| `FileSecretStore.kt`        | JVM：一个 namespace 一个 `0600` 的 JSON 文件，**不加密，也不假装加密**     |
| Web                         | 没有实现，见下面"为什么 web 不做"                                         |

平台实现由 App 自己构造（都要平台参数，没法在 common 里 `expect` 一个统一工厂），
和 `brick_storage` 的 `KeyValueStore` 是一套约定。

### Android 为什么是 DataStore + 整文件加密

- **不用 SharedPreferences**：它的 `apply()` 是异步落盘，进程被杀可能丢掉最后一次写入；口令丢一次，
  加密库就永久打不开。DataStore 的写入是"写临时文件 + 原子替换"，要么旧的要么新的，没有半截。
- **整文件加密，不是逐值加密**：自定义 `Serializer<Map<String, String>>`，`readFrom` 解密、`writeTo` 加密。
  `.bin` 里只有 `iv + 密文`，连 key 名（`db.passphrase`）都不落明文。
  这也是**不能**直接用 `brick_datastore` 或 `datastore-preferences` 的原因：`PreferencesSerializer` 是
  internal 的、格式钉死在 protobuf 上，替换不了落盘字节。
- **一个 namespace 一个 `DataStore` 实例，进程内缓存**：DataStore 对同一文件只允许一个活跃实例，
  第二次 `create` 直接抛 `IllegalStateException: There are multiple DataStores active for the same file`。
- **解不开 ≠ 没存过**：Keystore 密钥在"清除锁屏凭证 / 换机恢复"后失效，密文永远解不开。
  这种情况抛 `IllegalStateException`（带原因），调用方必须按"本地数据不可用"处理，
  绝不能当成 `null` 再生成新口令覆盖——那会静默毁掉用户的库。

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
Android 这套「自定义 `Serializer` + AES/GCM + `DataStoreFactory.create`」的形状在 JVM 上跑通过
（`datastore-core` 的 JVM 变体可解析）：存/取/删、重开可读且磁盘无明文、换 key 解不开，3 个用例全绿。
