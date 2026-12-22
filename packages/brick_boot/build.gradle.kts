import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 启动装配：把「平台构建信息 → AppConfig → HttpClient → 日志」这一串样板收进库里。
//
// 为什么值得单独一个模块，而不是让每个 app 抄一遍 KoinInit：
// 这段代码和业务零关系，却每个 app 一字不差地重复，而且**改一次要改 N 个 app**
// （比如以后要加 tokenProvider、要按环境分 baseUrl）。放进库里，app 侧就只剩一行调用。
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    id("brick.publishing")
}

kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()
    jvm {
        // Maven Central 要求每个 JVM 产物带源码包
        withSourcesJar()
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "io.github.lee.brick.kmp.boot"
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
            // 必须是 api：`brickBootModules(baseUrl, buildInfo)` 的公共签名里就是 BuildInfo / AppConfig，
            // 消费者只依赖 brick_boot 时得能直接引用这两个类型
            api(project(":brick_config"))
            // 同样是 api：容器对外给的就是 `HttpClient` + `AppConfig`，业务侧 `koinInject<HttpClient>()`
            // 需要 ktor-client-core 在编译类路径上（brick_network 已经 api 出来了）
            api(project(":brick_network"))
            // 公共签名里有 Module / Koin / KoinAppDeclaration，写 implementation 会让消费者编译不过
            api(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
