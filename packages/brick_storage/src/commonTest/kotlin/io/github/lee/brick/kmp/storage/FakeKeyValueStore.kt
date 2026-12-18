package io.github.lee.brick.kmp.storage

/** 内存假实现，顺带能模拟读写失败。 */
class FakeKeyValueStore(
    private val map: MutableMap<String, String> = mutableMapOf(),
) : KeyValueStore {

    var failOnRead = false
    var failOnWrite = false

    override suspend fun getString(key: String): String? {
        if (failOnRead) error("read boom")
        return map[key]
    }

    override suspend fun putString(key: String, value: String) {
        if (failOnWrite) error("write boom")
        map[key] = value
    }

    override suspend fun remove(key: String) {
        map.remove(key)
    }

    override suspend fun clear() {
        map.clear()
    }

    fun raw(key: String): String? = map[key]
}
