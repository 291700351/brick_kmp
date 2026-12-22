import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 应用契约层：路由字符串 + 导航接口，**不引任何 UI / 网络 / 数据库依赖**。
//
// 这个 app 没有 web 目标：加密库（SQLCipher）没有 wasm 产物，见 apps/baby/README.md。
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
}

kotlin {
    jvmToolchain(17)

    iosArm64()
    iosSimulatorArm64()

    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    android {
        namespace = "io.github.lee.kmp.apps.baby.core"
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
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
