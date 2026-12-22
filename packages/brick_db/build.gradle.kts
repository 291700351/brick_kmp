import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    id("brick.publishing")
}

/*
 * 只声明 android / jvm / ios 三个目标：
 * - 浏览器没有可写的文件系统（OPFS 是异步 blob，SQLCipher 的 wasm 产物不存在），
 *   web 端的持久化请继续用 brick_storage 的 localStorage / IndexedDB 方案；
 * - 因此本模块**不能**被 js/wasmJs 目标的源码依赖。
 *
 * 注意运行期要求：sqlx4k 的 JVM / Android 产物是 **Java 21 字节码**，
 * 桌面端与单元测试需要 JDK 21（编译仍然输出 JVM 11 字节码）。
 */
kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()
    jvm {
        withSourcesJar()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }
    android {
        namespace = "io.github.lee.brick.kmp.db"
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
            api(libs.kotlinx.coroutines.core)
            // ISQLiteCipher 出现在公共签名里（openBrickDatabase 的返回值），所以是 api 不是 implementation
            api(libs.sqlx4k.sqlite.cipher)
        }
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

/**
 * 单元测试单独用 JDK 21 跑。
 *
 * sqlx4k 的 JVM / Android 产物是 Java 21 字节码（class 65），用 toolchain 17 的 launcher 起测试进程会直接
 * `UnsupportedClassVersionError`。编译目标不用动（仍然输出 JVM 11），只有跑测试的 JVM 需要 21。
 * 不给这一行，`:brick_db:jvmTest` 在 JDK 17 的机器上永远红，CI 也就只能把它排除在外。
 */
val testJdk21 = extensions.getByType<JavaToolchainService>().launcherFor {
    languageVersion.set(JavaLanguageVersion.of(21))
}
tasks.withType<Test>().configureEach { javaLauncher.set(testJdk21) }
