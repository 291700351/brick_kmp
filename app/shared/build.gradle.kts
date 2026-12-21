import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    jvm {
        // 与 packages / features 保持一致：全仓 jvm 目标 11（Compose MP 最低要求）
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
        binaries.executable()
    }
    wasmJs {
        browser()
        binaries.executable()
    }
    android {
        namespace = "io.github.lee.kmp.apps.brick.app.shared"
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
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    sourceSets {
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
        }
        commonMain.dependencies {
            api(project(":core"))
            // BrickTheme 在设计系统层（packages/brick_ui），feature 也用同一份，不能放 app 里
            implementation(project(":brick_ui"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            // NavHost + AppNavHost（app 层的唯一导航装配点）
            implementation(libs.navigation.compose)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            // KMP 版 lifecycle（androidx 那两个是 Android 专属坐标，js/wasm/ios 解析不到）
            implementation(libs.jetbrains.lifecycle.viewmodelCompose)
            implementation(libs.jetbrains.lifecycle.runtimeCompose)

            // feature 模块：目录 features/demo 被 settings 自动注册成 :demo
            implementation(project(":demo"))
            // createHttpClient()：真客户端的入口（AppModule 里 DEMO_USE_MOCK=false 时走这条）
            implementation(project(":brick_network"))
            // AppGraph 里的 MockEngine（换成真网络时删掉，改用平台引擎）
            implementation(libs.ktor.client.mock)
            // KoinApplication：整个 app 的容器只在这里起一次
            implementation(libs.koin.compose)
            // koinViewModel()（feature 页面里用，声明在这里是为了 app 层也能直接取 VM）
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jsMain.dependencies {
            implementation(libs.wrappers.browser)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
