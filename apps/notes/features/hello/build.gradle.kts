import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// feature 模块：一个目录 = 一个 Gradle 模块（`apps/<app>/features/<name>` 自动 include）。
// 复制整个目录改名即可，记得同步改：目录名、下面 android { namespace }、src/ 下的包路径。
//
// **不要**依赖别的 feature：跨 feature 跳转走 `:apps:notes:core` 的路由契约。
plugins {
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
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "io.github.lee.kmp.apps.notes.feature.hello"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        androidResources { enable = false }
        withHostTest { isIncludeAndroidResources = false }
    }

    sourceSets {
        commonMain.dependencies {
            // 路由契约 + Koin 的 module {}（由 :core 带出来）
            api(project(":apps:notes:core"))

            // 设计系统（BrickTheme / 间距 / 控件）。feature 和 app 用同一份，不该各搭一套
            api(project(":brick_ui"))

            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)

            // NavGraphBuilder 扩展用它声明路由
            api(libs.navigation.compose)
            // viewModel { } / koinViewModel() 来自 JetBrains 版 lifecycle，不是 androidx 那两个坐标
            api(libs.jetbrains.lifecycle.viewmodelCompose)
            api(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
