package io.github.lee.kmp.apps.baby.platform

import io.github.lee.brick.kmp.secrets.KeychainSecretStore
import io.github.lee.brick.kmp.secrets.SecretStore

/** iOS：Keychain（`kSecClassGenericPassword`）。 */
actual fun platformSecretStore(): SecretStore = KeychainSecretStore(namespace = "baby")
