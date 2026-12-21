package io.github.lee.kmp.apps.brick

import io.github.lee.brick.kmp.secrets.SecretStore

/**
 * 内存版 [SecretStore]，**只给 Web 端 demo 用**。
 *
 * `brick_secrets` 明确不提供 Web 实现：浏览器没有等价能力，`localStorage` 是明文，
 * 包一层只会给人"已加密"的错觉。所以 Web 上这套 demo 的登录态"刷新页面就没了"——
 * 这是**刻意的降级**，不是 bug。真要 Web 持久登录，就得自己做后端会话 cookie（HttpOnly），
 * 而不是把 token 塞进 localStorage。
 *
 * 放在 commonMain 而不是 jsMain：wasmJs 也要用，两个平台各写一份没有意义。
 */
class InMemorySecretStore : SecretStore {

    private val values: MutableMap<String, String> = mutableMapOf()

    override suspend fun getString(key: String): String? = values[key]

    override suspend fun putString(key: String, value: String) {
        values[key] = value
    }

    override suspend fun remove(key: String) {
        values.remove(key)
    }
}
