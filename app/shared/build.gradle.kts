import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // `DemoBackend` 里那两个 `@Serializable` 请求体需要它。
    // **缺了它也能编译**：`@Serializable` 只是个注解，`decodeFromString<T>` 是 inline reified，
    // 都能过编译期——但生成不出 `serializer()`，一直到运行时才炸：
    // `Serializer for class 'MockLoginBody' is not found. ... serialization compiler plugin is applied`。
    // 之前 demo 登录永远回"请求体不是合法 JSON"，根因就是这里少了一行（runCatching 把异常吞了）。
    // feature 模块都装了它，app/shared 声明了 @Serializable 也必须装。
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    // 全仓统一：编译用 JDK 17，jvm / android 产出 11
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
            // 图片：AppRoot 里装一次 BrickImageProvider，列表页用 BrickImage
            implementation(project(":brick_image"))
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
            // 登录 feature：LoginScreen + AuthRepository（目录 features/auth → :auth）
            implementation(project(":auth"))
            // 配置：baseUrl 归一化 + 环境 → 日志阈值
            implementation(project(":brick_config"))
            // 日志：BrickLog.install 在 startBrickKoin 里装一次
            implementation(project(":brick_log"))
            // 登录态：SecretSession 同时喂 UI（Session）和网络层（TokenProvider）
            implementation(project(":brick_session"))
            // SecretStore：token 落各平台安全存储（Android Keystore / iOS Keychain / 桌面 0600 文件）
            implementation(project(":brick_secrets"))
            // createHttpClient()：真客户端的入口（换真后端时 appModule 改用这个）
            implementation(project(":brick_network"))
            // MockEngine + DemoBackend：换成真网络时这两个一起删
            implementation(libs.ktor.client.mock)
            // KoinApplication：整个 app 的容器只在这里起一次
            implementation(libs.koin.compose)
            // koinViewModel()（feature 页面里用，声明在这里是为了 app 层也能直接取 VM）
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            // 桌面版 secrets 目录：~/.brick-demo（AppDirs 只有 jvmMain 的工厂）
            implementation(project(":brick_file"))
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
