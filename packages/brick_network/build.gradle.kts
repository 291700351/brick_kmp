import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)

    alias(libs.plugins.kotlinSerialization)
    id("brick.publishing")
}

kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()
    jvm {
        // Maven Central 要求每个 JVM 产物带源码包
        withSourcesJar()
        // 必须显式钉 11：jvmToolchain(17) 会把 jvm 目标的 jvmTarget 默认成 17，
        // 而 commonMain 里的 inline（apiCall / mapData / launchSafe）跨模块内联时
        // 版本必须一致，否则报 "Cannot inline bytecode built with JVM target 17 into ... 11"
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "io.github.lee.brick.kmp.network"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            // put your Multiplatform dependencies here
            api(project(":brick_foundation"))
            // 公开签名里出现 Logger（debug 日志能接管），所以是 api；Ktor 的 Logging 输出也转给它
            api(project(":brick_log"))
            api(libs.ktor.client.core)
            // 只在 brickDefaults() 内部 install，公共签名里没有，降到 implementation
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            // 必须是 api：`createHttpClient(logLevel = ...)` / `brickDefaults(logLevel = ...)` 的**公共签名**
            // 就是 Ktor 的 `io.ktor.client.plugins.logging.LogLevel`，还给了 `LogLevel.toKtor()`。
            // 写成 implementation 时 App 侧只在自己的模块里编译才报
            // "Cannot access class 'io.ktor.client.plugins.logging.LogLevel'"
            api(libs.ktor.client.logging)
            api(libs.kotlinx.serialization.json)
        }
        // 引擎实现只能 implementation：写成 api 会把 Android 的 okhttp 塞进 iOS 的公共元数据，
        // 而 iOS 那边根本没有这个 artifact 的产物
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        webMain.dependencies {
            // 同一个 ktor-client-js 同时发布 js 与 wasmJs 产物，两个 Web 目标共用一份 actual
            implementation(libs.ktor.client.js)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
