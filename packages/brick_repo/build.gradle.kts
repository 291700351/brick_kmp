import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("brick.publishing")
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    // commonTest 里的 @Serializable DTO 需要它。**生产代码用不到**，但少了插件照样能编过：
    // `decodeFromString<T>` 是 inline reified，只有运行期才因为没有 `serializer()` 而炸，
    // 再被 `apiCall` 收敛成 -2(SERIALIZATION)——NetworkRepositoryTest 的三个用例就是这么红的。
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()
    jvm {
        // Maven Central 要求每个 JVM 产物带源码包
        withSourcesJar()
        // 必须显式钉 11：jvmToolchain(17) 会把 jvm 目标的 jvmTarget 默认成 17，
        // 而 commonMain 里的 inline（apiCall / mapData / launchSafe）跨模块内联时
        // 版本必须一致，否则报 "Cannot inline bytecode built with JVM target 17 into ... 11"
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    js {
        browser()
    }
    wasmJs {
        browser()
    }
    android {
        namespace = "io.github.lee.brick.kmp.repository"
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
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":brick_foundation"))
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            // 与真实 ApiCall 的联动测试（依赖方向：repo 测试 → network → foundation）
            implementation(project(":brick_network"))
            implementation(libs.ktor.client.mock)
        }
    }
}
