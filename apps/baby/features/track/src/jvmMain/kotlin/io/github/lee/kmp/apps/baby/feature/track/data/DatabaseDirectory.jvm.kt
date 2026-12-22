package io.github.lee.kmp.apps.baby.feature.track.data

import io.github.lee.brick.kmp.db.jvmDatabaseDirectory

/** 桌面：`~/.baby/databases/`（由 `jvmDatabaseDirectory` 负责创建）。 */
internal actual fun databaseDirectory(): String = jvmDatabaseDirectory(appName = "baby")
