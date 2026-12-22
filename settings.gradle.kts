import java.io.FileNotFoundException


rootProject.name = "BrickKMP"

pluginManagement {
    // 约定插件（build-logic/src/main/kotlin/*.gradle.kts）
    includeBuild("build-logic")
    repositories {
        google {
            @Suppress("UnstableApiUsage")
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    @Suppress("UnstableApiUsage")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

//include(":app:androidApp")
//include(":app:desktopApp")
//include(":app:shared")
//include(":app:webApp")
//include(":core")
//include(":server")



fun loadLocalAll(path: String, block: File.() -> Unit) {
    val dir = File(rootDir, path)
    if (!dir.exists() || !dir.isDirectory) {
        throw FileNotFoundException("Can not load '$path' to project, the path may be not exists")
    }
    dir.listFiles()?.forEach {
        val fileName = it.name
        // 下划线开头 = 模板目录，不参与构建；*test 结尾 = 测试用的临时模块
        if (!fileName.startsWith("_") && !fileName.endsWith("test")) {
            if (it.isDirectory) {
                block(it)
            }
        }
    }
}

/**
 * 多 app 聚合：`apps/` 下每个目录 = 一个完整应用（core + features + shared + 四个宿主）。
 *
 * 为什么做成"一个仓库多个 app"而不是每个 app 一个仓库：
 * 所有 `brick_*` 走**本地 project 依赖**（`project(":brick_ui")`），改库代码立刻在 app 里生效，
 * 不需要 publishToMavenLocal 再升版本号。代价是这个仓库的 Gradle 构建会随 app 数量变长，
 * 所以只把确实要长期维护的 app 放进来。
 *
 * 目录由 `scripts/new-app.sh` 生成；**不在这里写死 app 名字**，生成完直接就能构建。
 */
fun loadApps(path: String) {
    val dir = File(rootDir, path)
    // 还没有任何 app 时不报错：仓库本身要能在"零 app"状态下正常构建
    if (!dir.exists() || !dir.isDirectory) return

    dir.listFiles()?.sortedBy { it.name }?.forEach { app ->
        if (!app.isDirectory || app.name.startsWith("_")) return@forEach

        // 每个 app 的模块集合固定；缺哪个就跳哪个（允许只留部分宿主）
        listOf("core", "shared", "androidApp", "desktopApp", "webApp").forEach { module ->
            val moduleDir = File(app, module)
            if (!moduleDir.isDirectory) return@forEach
            val modulePath = ":apps:${app.name}:$module"
            include(modulePath)
            project(modulePath).projectDir = moduleDir
            logger.quiet("> app $modulePath auto include for build")
        }

        // features/ 下每个目录 = 一个 feature，规则与根目录 features/ 一致
        File(app, "features").listFiles()?.sortedBy { it.name }?.forEach { feature ->
            val name = feature.name
            if (!feature.isDirectory || name.startsWith("_") || name.endsWith("test")) return@forEach
            val modulePath = ":apps:${app.name}:features:$name"
            include(modulePath)
            project(modulePath).projectDir = feature
            logger.quiet("> app feature $modulePath auto include for build")
        }
    }
}

//Load packages module
loadLocalAll("packages") {
    if (name.startsWith("brick_")) {
        logger.quiet("> model :$name auto include for build")
        include(":$name")
        project(":$name").projectDir = this.absoluteFile
    }
}

//Load features module
//  features/ 下每个目录 = 一个应用层 feature，注册成 :name（如 features/order -> :order）
//  下划线开头的（features/_feature 模板）不会进来
loadLocalAll("features") {
    logger.quiet("> feature :$name auto include for build")
    include(":$name")
    project(":$name").projectDir = this.absoluteFile
}

//Load apps（apps/<名字> 下的完整应用，scripts/new-app.sh 生成）
loadApps("apps")
