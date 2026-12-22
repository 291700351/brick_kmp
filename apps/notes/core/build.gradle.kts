import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 应用契约层：只有路由字符串 + 导航接口，**不引任何 UI / 网络依赖**。
//
// 为什么要单独一层：feature 之间要互相跳转，但绝不能互相 implementation——
// 那样会滚成一张网，改一个 DTO 全部 feature 重编。真正共享的只有"路由 + 参数 key"，
// 放这里谁都能引用，谁都不认识谁的页面。
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    jvmToolchain(17)

    // 不要加 iosX64()：org.jetbrains.androidx.* 没有 iosX64 变体，解析会 404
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
        namespace = "io.github.lee.kmp.apps.notes.core"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        // 纯 Kotlin，没有 res/，关掉省一次资源处理
        androidResources { enable = false }
        withHostTest { isIncludeAndroidResources = false }
    }

    sourceSets {
        commonMain.dependencies {
            // module { } / single { } / viewModelOf { } 从这里带出去，feature 不用各写一遍 Koin 版本
            api(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
