package io.github.lee.brick.kmp.secrets

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android 实现：**密钥在 Keystore 里，密文在 SharedPreferences 里。**
 *
 * 为什么不直接把口令存 SharedPreferences：`adb backup`、root、换机迁移都能把 xml 拷走，
 * 拷走就等于拿到 SQLCipher 的口令。这里存的是 `iv:密文`，密钥是 Keystore 里的 AES-256/GCM key——
 * 密钥不可导出，只有本 App 的进程能请求它做加解密，数据目录被拷走也解不开。
 *
 * 三条实现细节：
 * - 每次读写都新开一个 `Cipher`：Keystore 的 `SecretKey` 本身可以缓存，但 `Cipher` 不是线程安全的；
 * - GCM 的 IV 由 `cipher.iv` 给出，必须和密文一起存，否则解不开；
 * - **解不开就抛**：Keystore 密钥可能在"清除锁屏凭证 / 换机恢复"后失效，此时密文永远解不开。
 *   抛出去让上层决定（一般是提示用户本地数据不可用、重建库），绝不能当成"没存过"再生成新口令。
 */
class AndroidSecretStore(
    context: Context,
    private val namespace: String = "brick",
) : SecretStore {

    private val prefs = context.applicationContext
        .getSharedPreferences("$namespace.secrets", Context.MODE_PRIVATE)

    private val alias: String = "$namespace.secrets.key"

    /** 只缓存 SecretKey 引用，不缓存 Cipher。 */
    private val secretKey: SecretKey by lazy { loadOrCreateKey() }

    override suspend fun getString(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            decrypt(stored)
        } catch (e: Exception) {
            throw IllegalStateException(
                "$namespace.$key 解不开：Keystore 密钥可能已被系统删除（清除锁屏凭证 / 换机恢复），" +
                    "用 throwable 里的原因排查，别重新生成口令覆盖它",
                e,
            )
        }
    }

    override suspend fun putString(key: String, value: String) {
        prefs.edit().putString(key, encrypt(value)).apply()
    }

    override suspend fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return b64(cipher.iv) + SEPARATOR + b64(cipherText)
    }

    private fun decrypt(stored: String): String {
        val parts = stored.split(SEPARATOR)
        require(parts.size == 2) { "密文格式不认识：$stored" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, unb64(parts[0])))
        return cipher.doFinal(unb64(parts[1])).toString(Charsets.UTF_8)
    }

    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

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
        return generator.generateKey()
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun unb64(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val KEY_SIZE_BITS = 256
        const val SEPARATOR = ":"
    }
}
