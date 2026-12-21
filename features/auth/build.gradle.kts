// 登录 feature：由 features/demo 复制而来，只改了 namespace 与包路径
// settings.gradle.kts 的 loadLocalAll("features") 自动注册成 :auth，不用手写 include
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
        namespace = "io.github.lee.kmp.apps.brick.auth"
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
            // 路由契约（AppRoutes）与 AppNavigator 在 core；本 feature 只用后者（返回上一页）
            api(project(":core"))

            // 信封 / ResultStatus / AppException
            api(project(":brick_foundation"))
            // apiCall：发请求 + 解信封
            api(project(":brick_network"))
            // Repository 基类：异常映射 + 业务失败 → Failure
            api(project(":brick_repo"))
            // BaseViewModel（launchSafe）
            api(project(":brick_vm"))
            // BrickTheme 间距
            api(project(":brick_ui"))
            // TokenPair / Session：登录成功的凭证直接交给它，本模块不自己存 token
            api(project(":brick_session"))
            // AppConfig：baseUrl 由 app 注入，feature 里不写死环境地址
            api(project(":brick_config"))
            // BrickLog：登录失败这类"该进日志但不该弹给用户"的东西
            api(project(":brick_log"))

            api(libs.ktor.client.core)

            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)

            api(libs.jetbrains.lifecycle.viewmodelCompose)
            // koinViewModel()：页面默认参数的 VM 来源
            api(libs.koin.compose.viewmodel)
            // koinInject<Session>()：SessionCard 直接读登录态，不再建一层 VM
            api(libs.koin.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}
