import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 组合根：主题 + 全局 Scaffold + NavHost + Koin 装配。
// 四个宿主都只调这里的 `App()`，所以新增页面永远不会改动宿主。
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            // iOS 宿主的 ContentView.swift 里是 `import Shared`，改这个名字要同步改 Swift
            baseName = "Shared"
            isStatic = true
        }
    }

    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "__APP_ID__.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        androidResources { enable = false }
        withHostTest { isIncludeAndroidResources = true }
    }

    sourceSets {
        commonMain.dependencies {
            // 路由契约（AppRoutes / AppNavigator）
            api(project(":apps:__APP_NAME__:core"))

            // 设计系统：BrickTheme 在这一层，切主题只改它
            implementation(project(":brick_ui"))
            // 启动装配：平台构建信息 + AppConfig + HttpClient + 日志（BrickLog.install）全在库里，
            // app 侧只有 startBrickKoin 一行。它也 api 了 brick_log / brick_config / brick_network
            implementation(project(":brick_boot"))

            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)

            // app 层唯一的导航装配点
            implementation(libs.navigation.compose)
            implementation(libs.jetbrains.lifecycle.viewmodelCompose)
            implementation(libs.jetbrains.lifecycle.runtimeCompose)

            // feature：目录 apps/__APP_NAME__/features/hello 自动注册成这个 project 路径
            implementation(project(":apps:__APP_NAME__:features:hello"))

            // Koin：KoinApplication（@Preview 用）、koinInject、koinViewModel
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

dependencies {
    // Android 上 ui-tooling 要在 runtime classpath 才有布局检查器，debugImplementation 不够
    androidRuntimeClasspath(libs.compose.uiTooling)
}
