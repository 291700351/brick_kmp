package io.github.lee.brick.kmp.secrets

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlock
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * iOS 实现：Keychain 的 `kSecClassGenericPassword`。
 *
 * `namespace` 落在 `kSecAttrService`，`key` 落在 `kSecAttrAccount`——同一个 service 下
 * 一个账号一条记录，所以不用自己做"多条目文件"，Keychain 本身就是按主键查的。
 *
 * `kSecAttrAccessibleAfterFirstUnlock`：开机第一次解锁后就能读，后台任务、静默推送里也能取到口令；
 * 换成 `WhenUnlocked` 会让后台解密直接失败。**不用** `ThisDeviceOnly` 的取舍：
 * 这里保持可随 iCloud 钥匙串同步，如果业务要求"换机不能带走"，改
 * `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`。
 *
 * 内存管理：`CFDictionary` 的 key/value callbacks 是 `kCFType*`，会 retain 我们塞进去的对象，
 * 所以函数末尾统一 `CFRelease` 自己 retain 的那批（`refs` 列表），字典本身也在列表里。
 */
@OptIn(ExperimentalForeignApi::class)
class KeychainSecretStore(private val namespace: String = "brick") : SecretStore {

    override suspend fun getString(key: String): String? = memScoped {
        val refs = mutableListOf<CFTypeRef?>()
        val query = refs.dict(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to refs.cfString(namespace),
            kSecAttrAccount to refs.cfString(key),
            kSecReturnData to kCFBooleanTrue,
            kSecMatchLimit to kSecMatchLimitOne,
        )
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, result.ptr)
        val value = if (status == errSecSuccess) {
            (CFBridgingRelease(result.value) as? NSData)
                ?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding) as String? }
        } else {
            null
        }
        refs.release()
        value
    }

    override suspend fun putString(key: String, value: String) {
        // SecItemAdd 遇到已存在的条目返回 errSecDuplicateItem，所以先删再写，语义就是 upsert
        remove(key)
        memScoped {
            val refs = mutableListOf<CFTypeRef?>()
            val attributes = refs.dict(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to refs.cfString(namespace),
                kSecAttrAccount to refs.cfString(key),
                kSecValueData to refs.cfData(value),
                kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlock,
            )
            SecItemAdd(attributes, null)
            refs.release()
        }
    }

    override suspend fun remove(key: String) {
        memScoped {
            val refs = mutableListOf<CFTypeRef?>()
            val query = refs.dict(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to refs.cfString(namespace),
                kSecAttrAccount to refs.cfString(key),
            )
            SecItemDelete(query)
            refs.release()
        }
    }
}

/* ---------- CoreFoundation 桥接小工具：都在 memScoped 里用，refs 负责统一释放 ---------- */

@OptIn(ExperimentalForeignApi::class)
private fun MutableList<CFTypeRef?>.cfString(value: String): CFStringRef? =
    (CFBridgingRetain(value as NSString) as CFStringRef?).also { add(it) }

@OptIn(ExperimentalForeignApi::class)
private fun MutableList<CFTypeRef?>.cfData(value: String): CFTypeRef? {
    val data = (value as NSString).dataUsingEncoding(NSUTF8StringEncoding)
    return CFBridgingRetain(data).also { add(it) }
}

@OptIn(ExperimentalForeignApi::class)
private fun MutableList<CFTypeRef?>.dict(vararg pairs: Pair<CFStringRef?, CFTypeRef?>): CFDictionaryRef? {
    val dict = CFDictionaryCreateMutable(
        null,
        pairs.size.convert(),
        kCFTypeDictionaryKeyCallBacks.ptr,
        kCFTypeDictionaryValueCallBacks.ptr,
    )
    pairs.forEach { (k, v) -> CFDictionaryAddValue(dict, k, v) }
    add(dict)
    return dict
}

@OptIn(ExperimentalForeignApi::class)
private fun MutableList<CFTypeRef?>.release() = forEach { CFRelease(it) }
