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
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }
    js {
        nodejs()
    }
    wasmJs {
        nodejs()
    }
    android {
        namespace = "io.github.lee.brick.kmp.foundation"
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
            // put your Multiplatform dependencies here
            api(libs.kotlinx.serialization.json)
            api(libs.kotlinx.io.core)   // 仅为拿到跨平台的 IOException 类型

        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
