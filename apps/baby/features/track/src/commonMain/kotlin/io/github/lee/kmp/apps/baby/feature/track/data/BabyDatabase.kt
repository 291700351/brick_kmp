package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.brick.kmp.db.BrickDatabaseConfig
import io.github.lee.brick.kmp.db.DatabasePassphrases
import io.github.lee.brick.kmp.db.applyMigrations
import io.github.lee.brick.kmp.db.openBrickDatabase
import io.github.lee.brick.kmp.secrets.SecretStore
import io.github.smyrgeorge.sqlx4k.sqlite.cipher.ISQLiteCipher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 加密库的持有者：**懒打开 + 全进程单例**。
 *
 * 为什么不用 `single { openBrickDatabase(...) }`：`openBrickDatabase` 是 suspend 的，
 * 而 Koin 的 `single {}` 工厂不是；更重要的是打开失败（口令错、磁盘满）不该让整个 App 起不来——
 * 那样用户连报错界面都看不到。
 *
 * 口令存在 [SecretStore] 里（Android Keystore / iOS Keychain / 桌面 0600 文件），
 * 首次启动随机生成。**绝不能**放在 DataStore / SharedPreferences 里：那等于把钥匙和锁放同一个抽屉。
 */
class BabyDatabase(
    private val secrets: SecretStore,
    private val directory: String,
) {

    private val mutex = Mutex()
    private var opened: ISQLiteCipher? = null

    suspend fun db(): ISQLiteCipher = mutex.withLock {
        opened?.let { return it }

        val passphrase = secrets.getString(KEY_PASSPHRASE)
            ?: DatabasePassphrases.random().also { secrets.putString(KEY_PASSPHRASE, it) }

        val db = openBrickDatabase(
            directory = directory,
            config = BrickDatabaseConfig(fileName = FILE_NAME, passphrase = passphrase),
        )
        // migrate 自己管事务，不要套在外层 transaction 里
        db.applyMigrations(*TrackSchema.migrations()).getOrThrow()

        opened = db
        db
    }

    companion object {
        private const val KEY_PASSPHRASE = "db.passphrase"
        private const val FILE_NAME = "baby.db"
    }
}

/**
 * 库文件所在目录。
 *
 * 各平台只差"目录在哪"，所以用 expect 一个字符串函数，而不是 expect 一个数据库工厂：
 * 打开、迁移、口令管理只有这一份实现（和 `brick_db` 的取舍一致）。
 */
internal expect fun databaseDirectory(): String
