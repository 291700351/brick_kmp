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

include(":app:androidApp")
include(":app:desktopApp")
include(":app:shared")
include(":app:webApp")
include(":core")
include(":server")



fun loadLocalAll(path: String, block: File.() -> Unit) {
    val dir = File(rootDir, path)
    if (!dir.exists() || !dir.isDirectory) {
        throw FileNotFoundException("Can not load '$path' to project, the path may be not exists")
    }
    dir.listFiles()?.forEach {
        val fileName = it.name
        if (!fileName.startsWith("_") || !fileName.endsWith("test")) {
            if (it.isDirectory) {
                block(it)
            }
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



