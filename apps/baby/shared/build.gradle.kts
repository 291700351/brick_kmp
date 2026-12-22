import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 组合根：主题 + NavHost + Koin 装配。
//
// 没有 web 目标：brick_db 的 SQLCipher 没有 wasm 产物（见 ../README.md "为什么没有 Web 端"）。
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
            baseName = "Shared"
            isStatic = true
        }
    }

    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    android {
        namespace = "io.github.lee.kmp.apps.baby.shared"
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
            api(project(":apps:baby:core"))

            implementation(project(":brick_ui"))
            implementation(project(":brick_log"))
            // SecretStore：库口令 / 设备标识放这（各平台实现不同）
            api(project(":brick_secrets"))

            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)

            implementation(libs.navigation.compose)
            implementation(libs.jetbrains.lifecycle.viewmodelCompose)
            implementation(libs.jetbrains.lifecycle.runtimeCompose)

            implementation(project(":apps:baby:features:track"))

            // api：startBrickKoin() 的返回值就是 Koin，宿主（main.kt / Application）要能看见这个类型
            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        // 桌面：FileSecretStore 要一个目录（~/.baby/secrets）
        jvmMain.dependencies {
            implementation(project(":brick_file"))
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
    // Android 上 ui-tooling 要在 runtime classpath 才有布局检查器
    androidRuntimeClasspath(libs.compose.uiTooling)
}
