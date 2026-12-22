import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    // 与 packages / features / app 保持一致：编译用 JDK 17，产出 JVM 11
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()
    jvm {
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
        namespace = "io.github.lee.kmp.apps.brick.core"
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
            // DI 坐标只在 core 声明一处：feature 全部 api(project(":core"))，
            // 于是每个 feature 都能写 module { } / single { } / get() / viewModelOf()，
            // 但**版本只有这一个地方定**——否则 7 个 feature 各写一遍 Koin，
            // 迟早出现一个模块写 4.1 一个写 4.2 的版本漂移。
            api(libs.koin.core)
            api(libs.koin.core.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
