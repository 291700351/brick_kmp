package io.github.lee.kmp.apps.baby.platform

import android.content.Context
import io.github.lee.brick.kmp.secrets.AndroidSecretStore
import io.github.lee.brick.kmp.secrets.SecretStore
import org.koin.mp.KoinPlatformTools

/**
 * Android：`AndroidSecretStore` 用 Keystore 里的 AES key 加密整份 DataStore。
 *
 * 只在容器起来之后调用（`AppApplication` 里 `androidContext(this)`）——[io.github.lee.kmp.apps.baby.di.appModule]
 * 是懒加载，天然满足。
 */
actual fun platformSecretStore(): SecretStore {
    val context: Context = KoinPlatformTools.defaultContext().get().get()
    return AndroidSecretStore(context = context, namespace = "baby")
}
