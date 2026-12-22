// feature 模块模板：复制整个目录，改名后必须改这 4 处
//   1. 目录名 features/_feature -> features/order（下划线开头不会被自动 include）
//   2. android { namespace = ... } 与 src/ 下的包路径
//   3. 本文件顶部的注释与 README.md
//   4. 无需改 settings.gradle.kts —— features/ 下除 _ 开头外会自动 include
//
// 注意：**不要**加 id("brick.publishing")。feature 是应用层代码，不发布到 Maven。
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)

    // 不要加 iosX64()：org.jetbrains.androidx.lifecycle 没有 iosX64 变体，会 404
    iosArm64()
    iosSimulatorArm64()
    jvm {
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
        namespace = "io.github.lee.kmp.apps.brick.feature"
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
            // 路由契约（AppRoutes）与 AppNavigator 都在这里，跨 feature 跳转靠它，
            // 不要改成依赖别的 feature 模块
            api(project(":core"))

            // feature 直接吃 packages 那一套：foundation -> network -> repo -> vm -> page
            api(project(":brick_foundation"))
            api(project(":brick_network"))
            api(project(":brick_repo"))
            api(project(":brick_vm"))
            api(project(":brick_page"))
            api(project(":brick_ui"))

            // AppConfig.baseUrl：地址的唯一来源（feature 里不写第二份）
            api(project(":brick_config"))

            // HttpClient 由 app 注入，这里只用到类型与 HttpRequestBuilder
            api(libs.ktor.client.core)

            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)

            // viewModel { } 来自这里，不是 androidx.lifecycle:lifecycle-viewmodel-compose
            api(libs.jetbrains.lifecycle.viewmodelCompose)
            // NavGraphBuilder 扩展用它声明路由
            api(libs.navigation.compose)
            // koinViewModel()：页面默认参数的 VM 来源；module { } / viewModelOf 由 :core 带过来
            api(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
