package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.brick.kmp.db.iosDatabaseDirectory

/** iOS：Application Support 目录（临时目录会被系统清，不能放数据库）。 */
internal actual fun databaseDirectory(): String = iosDatabaseDirectory()
