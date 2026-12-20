// 新模块模板：复制整个目录，改名后必须改这 4 处
//   1. 目录名 packages/_xxx -> packages/brick_xxx
//   2. 下面的 android { namespace = ... }
//   3. src/ 下的包路径 io/github/lee/brick/kmp/xxx
//   4. 追加一个 README.md（参考 brick_repo/README.md 的结构）
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("brick.publishing")
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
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
        namespace = "io.github.lee.brick.kmp.placeholder"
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
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
