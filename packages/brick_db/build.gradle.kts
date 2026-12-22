import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    id("brick.publishing")
}

/*
 * 五个目标，覆盖 Android / iOS / macOS / Linux / Windows（后三个都是 jvm）/ Web。
 *
 * web 上**没有 SQLCipher**：`sqlx4k-sqlite-cipher` 只发 android / androidnative / ios / jvm /
 * linux / macos / mingw，没有 wasm-js。所以 wasmJs 这一支换用非加密的 `sqlx4k-sqlite`
 * （官方 `@sqlite.org/sqlite-wasm` 跑在 Web Worker 里，文件落 OPFS，刷新后仍在）。
 *
 * 代价必须写清楚：**浏览器里的库文件是明文的**，`passphrase` 在 wasm 上被忽略。
 * 用 `brickDatabaseEncryption` 查询当前平台能不能加密，别让 UI 假装有。
 *
 * 另外 `sqlx4k-sqlite` 也没有 js 产物（只有 wasm-js），所以本模块**不能**声明 js 目标；
 * 依赖它的模块如果还要 js 目标，只能在 wasmJs 源集里用它。
 *
 * 运行期要求：sqlx4k 的 JVM / Android 产物是 **Java 21 字节码**，
 * 桌面端与单元测试需要 JDK 21（编译仍然输出 JVM 11 字节码）。
 */
kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }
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
            // Driver 出现在公共签名里（openBrickDatabase 返回 BrickSql = Driver），所以是 api
            api(libs.sqlx4k.core)
        }
        // 三端：SQLCipher，文件本身加密
        androidMain.dependencies {
            implementation(libs.sqlx4k.sqlite.cipher)
        }
        jvmMain.dependencies {
            implementation(libs.sqlx4k.sqlite.cipher)
            // 库文件放哪要和 AppDirs 保持一致（上面是 files 目录），路径逻辑只写一份
            implementation(project(":brick_file"))
        }
        iosMain.dependencies {
            implementation(libs.sqlx4k.sqlite.cipher)
        }
        // web：非加密 sqlite + OPFS；encryption 缺失时要能提示，所以带日志
        wasmJsMain.dependencies {
            implementation(libs.sqlx4k.sqlite)
            implementation(project(":brick_log"))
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
