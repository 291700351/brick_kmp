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
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "io.github.lee.brick.kmp.vm"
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
            enable = false
        }
        withHostTest {
            isIncludeAndroidResources = false
        }
    }
    sourceSets {
        commonMain.dependencies {
            // 只依赖 foundation 的状态模型，刻意不依赖 brick_repo：fetch() 返回 ResultStatus 即可
            api(project(":brick_foundation"))
            // 原生 ViewModel 的 KMP 版；注意是 org.jetbrains.androidx，不是 androidx.lifecycle
            api(libs.jetbrains.lifecycle.viewmodel)
            // BaseViewModel 直接用 Flow/stateIn/launch，brick_foundation 不导出 coroutines，必须自己声明
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
