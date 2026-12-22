# brick_db

加密 SQLite：**SQLCipher + sqlx4k**，Android / iOS / macOS / Linux / Windows 同一套 API，同一个内核；
Web（wasmJs）用官方 `@sqlite.org/sqlite-wasm` + OPFS，**同一份 commonMain 代码，但没有文件加密**。

## 为什么是 sqlx4k，不是 SQLDelight

要的是"**文件本身加密**"，不是"读写方便"。

| 方案                                         | Android 加密 | iOS 加密                                                                    | 结论             |
|----------------------------------------------|--------------|-----------------------------------------------------------------------------|------------------|
| SQLDelight + `net.zetetic:sqlcipher-android` | ✅           | ❌ SQLCipher 官方明确说 KMP 的 iOS 不支持，要自己 cinterop + CocoaPods 链接 | 只能加密一半     |
| Room KMP + SQLCipher                         | ✅           | ❌ 同上                                                                     | 同上             |
| **sqlx4k-sqlite-cipher**                     | ✅ JNI       | ✅ FFI                                                                      | 三个目标行为一致 |

代价（必须知道）：

- **Java 21 字节码**。sqlx4k 的 JVM / Android 产物是 class 65，所以桌面 App 和单元测试要 **JDK 21**
  （编译仍然输出 JVM 11 字节码）。`./gradlew :brick_db:jvmTest` 在 JDK 17 上会报
  `UnsupportedClassVersionError: class file version 65.0`。
- 不是 SQLDelight 那种编译期校验的 DSL，就是**裸 SQL + 命名参数**。对"薄封装"这个定位反而是对的：
  不引入 codegen 插件、不生成 schema 类、`.sq` 文件不需要额外构建步骤。
- 浏览器没有 SQLCipher 的产物，所以 web 走 `sqlx4k-sqlite`（非加密）+ OPFS，见下面「平台差异」。

## 用法

```kotlin
// 1. 口令：一次性生成，然后存进 Keystore / Keychain —— 用 brick_secrets 的 SecretStore（见下一节）
val passphrase = secrets.getString("db.passphrase")
    ?: DatabasePassphrases.random().also { secrets.putString("db.passphrase", it) }   // 32 字节 hex

// 2. 打开：一个库文件全进程只能有一个实例，AppGraph 里单例
//    返回 brick_db.BrickSql（= sqlx4k.Driver），三端和 web 是同一个类型
val db = openBrickDatabase(
    directory = androidDatabaseDirectory(context),   // 或 iosDatabaseDirectory() / jvmDatabaseDirectory()
                                                    // web 上这个参数被忽略（OPFS 按 fileName 平铺）
    config = BrickDatabaseConfig("brick.db", passphrase),
)

// 3. 迁移
db.applyMigrations(
    BrickMigration(1, "init", "create table note(id integer primary key, body text not null);"),
    BrickMigration(2, "add_ctime", "alter table note add column ctime integer not null default 0;"),
).getOrThrow()

// 4. 读写（sqlx4k 的原生 API，suspend + Result）
db.execute("insert into note(body) values (?);", )      // 命名/位置参数用 Statement
db.fetchAll("select id, body from note;").getOrThrow().rows.map { it.get("body").asString() }

// 5. 事务
db.transaction { tx -> tx.execute("update note set body = 'x' where id = 1;").getOrThrow() }
```

## 平台差异（Web）

| | Android / iOS / 桌面 | Web（wasmJs） |
|---|---|---|
| 驱动 | `sqlx4k-sqlite-cipher`（SQLCipher） | `sqlx4k-sqlite`（官方 `@sqlite.org/sqlite-wasm`） |
| 文件加密 | ✅ 文件本身加密 | ❌ **明文**，`passphrase` 被忽略（只会打一条 WARN） |
| 持久化 | 应用私有目录 | 源站 OPFS，刷新后仍在 |
| 连接 | `maxConnections` 可调 | 固定 1（上游对文件库只开一个连接，调大无效） |
| 并发 | 多连接 + WAL | **同一个库同时只能一个标签页用**，回滚日志模式 |
| 迁移 | `applyMigrations(*BrickMigration)` | 同左（浏览器没有目录可扫，SQL 必须走参数传） |

用 `brickDatabaseEncryption` 判断当前平台的能力，别在设置页上假装浏览器也加密：

```kotlin
when (brickDatabaseEncryption) {
    BrickDatabaseEncryption.Supported -> Text("本机数据库已加密")
    BrickDatabaseEncryption.Unavailable -> Text("浏览器版不加密，仅本机缓存")
}
```

web 端还要知道的三件事：

1. **配额由浏览器决定**，没有可靠的查询接口；用户清站点数据就等于删库，导出功能要在明确的位置提示。
2. **多标签页会失败**：同一个库文件被第二个标签页打开会报错，别假设"开几个 tab 都行"。
3. **Safari 需要实测**：OPFS 的支持度和配额策略与 Chrome 不同，别只在 Chrome 上验收。

## 口令放哪（决定加密是否真的成立）

`DatabasePassphrases.random()` 只负责生成，存哪儿由 `brick_secrets` 负责
（`AndroidSecretStore` / `KeychainSecretStore` / `FileSecretStore`）。**存在明文的 SharedPreferences / DataStore / 文件里，
等于没加密**——攻击者拿到文件就能解密库。

| 平台    | 正确位置                                                          | 备注                                                                     |
|---------|-------------------------------------------------------------------|--------------------------------------------------------------------------|
| Android | Android Keystore 生成 AES key，用它把整个 DataStore 文件加密后落盘 | 见 `brick_secrets`；别用 SharedPreferences（写入不原子，可能丢最后一次） |
| iOS     | Keychain（`kSecClassGenericPassword`）                            | 别放 `UserDefaults`                                                      |
| JVM     | 没有 OS 级密钥库                                                  | 只能靠文件权限 + 账户隔离；真隔离要自己接 macOS Keychain / Windows DPAPI |

上面这张表不是建议，**代码就是按它写的**：`packages/brick_secrets` 的
`AndroidSecretStore`（Keystore AES-GCM）、`KeychainSecretStore`（Keychain）、
`FileSecretStore`（`0600` JSON，明确不加密）。

`BrickDatabaseConfig` 会在口令含 NUL（`\u0000`）时直接抛异常——SQLCipher 的 `PRAGMA key` 是字符串，
遇到 NUL 会静默截断，表现为"口令看起来对但打不开库"。

## 三个坑

**1. 明文库 → 加密库要显式迁移。** 已有的 `plain.db` 不能原地加密。做法：用空口令打开明文库、
把数据读出来、用新口令建 `enc.db` 写进去、删掉旧文件（`sqlcipher_export()` 也能做，但要 `ATTACH`）。

**2. 口令错时抛 `SQLError`，不是 `Result.failure`。** `openBrickDatabase` 是懒连接，
第一次查询才会校验 key，抛的是 `SQLError(code = 26, "file is not a database")`。
所以"打开"这一步不要假设能用 `Result` 兜住，用 `runCatching` 或 `transactionCatching`。

**3. 一个文件一个实例。** 内部带连接池，同一文件再开一个会抢锁；单例 + 退出时 `close()`。

## 验证

```bash
./gradlew :brick_db:jvmTest      # 需要 JDK 21
```

6 个用例，其中三个是"加密真的生效"的硬证据：

| 用例                       | 断言                                                     |
|----------------------------|----------------------------------------------------------|
| 加密库能正常写入读取       | 建表 / 插入 / 查询结果正确                               |
| **文件确实被加密**         | 文件头**不是** `SQLite format 3`，且全文搜不到插入的明文 |
| **口令错误打不开**         | 换口令后查询抛 `SQLError(26)`                            |
| 不传口令就是明文库         | 文件头是 `SQLite format 3`（对照组）                     |
| 迁移按版本执行且可重复调用 | 两次 `applyMigrations` 不报错，表存在                    |
| 口令不能含 NUL 字符        | 构造 `BrickDatabaseConfig` 抛 `IllegalArgumentException` |
