import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("brick.publishing")
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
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
        namespace = "io.github.lee.brick.kmp.image"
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
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            // ImageLoader / AsyncImage 出现在公共 API 里，所以是 api
            api(libs.coil.compose)
            // createBrickImageLoader 的 httpClient 参数就是 Ktor 的 HttpClient
            api(libs.ktor.client.core)
            // 只有 createBrickImageLoader 内部 new 一个 fetcher，公共签名里没有
            implementation(libs.coil.network.ktor3)
        }
    }
}
