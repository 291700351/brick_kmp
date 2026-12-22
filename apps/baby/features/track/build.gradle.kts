import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 记录 feature：三键喂奶/睡眠/尿布 + 今日摘要。v1 只有这一个功能模块。
//
// 没有 web 目标：brick_db（SQLCipher）只有 android / jvm / ios 三个产物，
// 声明一个 wasm 目标会让 commonMain 引用 ISQLiteCipher 直接编不过。
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // 快照导出/导入要序列化：家庭同步 v1 就是传一个 JSON 文件
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()

    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    android {
        namespace = "io.github.lee.kmp.apps.baby.feature.track"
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
            api(project(":apps:baby:core"))

            // 设计系统（BrickTheme / 间距 / 控件）
            api(project(":brick_ui"))

            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.navigation.compose)
            api(libs.jetbrains.lifecycle.viewmodelCompose)
            api(libs.koin.compose.viewmodel)

            // 加密 SQLite：db 只在这里用，但 `api(libs.sqlx4k...)` 由它带出 Statement / ISQLiteCipher
            implementation(project(":brick_db"))
            // 日志：记录失败要能被看见，正式版也不该静默
            implementation(project(":brick_log"))
            // 口令存储：库的口令放 Keystore / Keychain，不能和库文件放一起。
            // api 而不是 implementation：TrackRepository 的构造参数里就出现了 SecretStore
            api(project(":brick_secrets"))

            implementation(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        // DAO 的往返测试跑在 JVM 上（加密库在这个平台有 JNI 产物）
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

/**
 * sqlx4k / brick_db 的 JVM 产物是 Java 21 字节码（class 65），toolchain 17 起测试进程会直接
 * `UnsupportedClassVersionError`。编译目标仍是 JVM 11，只有跑测试的 launcher 要 21。
 */
val testJdk21 = extensions.getByType<JavaToolchainService>().launcherFor {
    languageVersion.set(JavaLanguageVersion.of(21))
}
tasks.withType<Test>().configureEach { javaLauncher.set(testJdk21) }
