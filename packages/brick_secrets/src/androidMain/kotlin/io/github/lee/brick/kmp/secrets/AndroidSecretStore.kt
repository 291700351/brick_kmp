package io.github.lee.brick.kmp.secrets

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android 实现：**Keystore 里的 AES-256/GCM 密钥 + DataStore 落盘，加密的是整个文件。**
 *
 * 三条设计决定（都和"别把口令写进普通存储"有关）：
 *
 * 1. **用 DataStore 而不是 SharedPreferences**：DataStore 的写入是"写临时文件 + 原子替换"，
 *    杀进程不会留下半截文件；SharedPreferences 的 `apply()` 在进程被杀时可能丢最后一次写入，
 *    而口令丢了 = 库再也打不开。
 * 2. **整文件加密，不是逐值加密**：自定义 `Serializer<Map<String, String>>`，`readFrom` 解密、
 *    `writeTo` 加密。这样连 key 名（比如 `db.passphrase`）都不落明文，`.bin` 里只有
 *    `iv(12 字节) + 密文`。用 preferences-core 做不到——它的 `PreferencesSerializer` 是 internal 的，
 *    显卡死的 protobuf，替换不了。
 * 3. **解不开就是 CorruptionException → 包装成 IllegalStateException**：Keystore 密钥可能在
 *    "清除锁屏凭证 / 换机恢复"后失效，此时密文永远解不开。上层必须按"本地数据不可用"处理，
 *    绝不能当成"没存过"再生成新口令去覆盖。
 *
 * 用 `context.filesDir/secrets/<namespace>.bin`：不放 `cacheDir`（会被系统清），也不放外部存储。
 */
class AndroidSecretStore(
    context: Context,
    private val namespace: String = "brick",
) : SecretStore {

    private val dataStore: DataStore<Map<String, String>> =
        SecretDataStores.of(context.applicationContext, namespace)

    override suspend fun getString(key: String): String? = guardedGet(namespace) {
        dataStore.data.first()[key]
    }

    override suspend fun putString(key: String, value: String) {
        guardedGet(namespace) {
            dataStore.updateData { it + (key to value) }
        }
    }

    override suspend fun remove(key: String) {
        guardedGet(namespace) {
            dataStore.updateData { it - key }
        }
    }
}

/** 把"解不开"统一翻成 `IllegalStateException`，语义见 [SecretStore] 的约定。 */
private inline fun <T> guardedGet(namespace: String, block: () -> T): T =
    try {
        block()
    } catch (e: CorruptionException) {
        throw IllegalStateException(
            "密钥库解不开（$namespace）：Android Keystore 里的密钥可能已被系统删除" +
                "（清除锁屏凭证 / 换机恢复）。旧数据已经取不回，上层要按「本地数据不可用」处理，不能重新生成口令覆盖它",
            e,
        )
    } catch (e: java.io.IOException) {
        throw IllegalStateException("密钥库文件读写出错（$namespace）", e)
    }

/**
 * 一个 namespace 一个 `DataStore`，进程内缓存。
 *
 * 必须缓存：DataStore 对同一个文件只允许一个活跃实例，第二次 `create` 会直接抛
 * `IllegalStateException: There are multiple DataStores active for the same file`——
 * 预览、单测、和正式启动同时跑时很容易踩到。
 */
private object SecretDataStores {

    private const val DIRECTORY = "secrets"

    private val stores = mutableMapOf<String, DataStore<Map<String, String>>>()

    fun of(context: Context, namespace: String): DataStore<Map<String, String>> =
        synchronized(stores) {
            stores.getOrPut(namespace) {
                val dir = File(context.filesDir, DIRECTORY)
                dir.mkdirs()
                DataStoreFactory.create(
                    serializer = EncryptedSecretsSerializer { SecretKeys.of("$namespace.secrets.key") },
                    scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                    produceFile = { File(dir, "$namespace.bin") },
                )
            }
        }
}

/**
 * `Map<String, String>` 和磁盘之间的编解码：JSON → AES/GCM → `iv + 密文`。
 *
 * 文件为空（DataStore 首次创建）视为空 map；解密失败抛 [CorruptionException]，
 * 由 [guardedGet] 翻成业务能理解的说法。
 */
private class EncryptedSecretsSerializer(
    private val key: () -> SecretKey,
) : Serializer<Map<String, String>> {

    override val defaultValue: Map<String, String> = emptyMap()

    override suspend fun readFrom(input: InputStream): Map<String, String> {
        val payload = input.readBytes()
        if (payload.isEmpty()) return defaultValue
        val plain = try {
            decrypt(payload)
        } catch (e: Exception) {
            throw CorruptionException("secrets 文件解不开：Keystore 密钥可能已失效", e)
        }
        return Json.parseToJsonElement(plain.decodeToString())
            .jsonObject
            .mapValues { (_, value) -> value.jsonPrimitive.content }
    }

    override suspend fun writeTo(t: Map<String, String>, output: OutputStream) {
        val json = buildJsonObject { t.forEach { (k, v) -> put(k, v) } }
        output.write(encrypt(json.toString().encodeToByteArray()))
    }

    /** GCM 的 IV 每次随机生成，必须和密文一起落盘。 */
    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(payload: ByteArray): ByteArray {
        require(payload.size > IV_SIZE) { "密文长度不合法" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, payload, 0, IV_SIZE))
        return cipher.doFinal(payload, IV_SIZE, payload.size - IV_SIZE)
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}

/** Keystore 里的密钥：不存在就生成，存在就复用（不可导出，只有本 App 能请求它加解密）。 */
private object SecretKeys {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_SIZE_BITS = 256

    private val cache = mutableMapOf<String, SecretKey>()

    fun of(alias: String): SecretKey = synchronized(cache) {
        cache.getOrPut(alias) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
            if (existing != null) {
                existing.secretKey
            } else {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                generator.init(
                    KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(KEY_SIZE_BITS)
                        .build(),
                )
                generator.generateKey()
            }
        }
    }
}
