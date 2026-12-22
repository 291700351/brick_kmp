import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    js {
        browser()
        binaries.executable()
    }

    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":apps:__APP_NAME__:shared"))
            implementation(libs.compose.ui)

            // `App(onNavHostReady = { it.bindToBrowserNavigation() })` 的 lambda 参数是 NavController，
            // 而 shared 里的 navigation 是 implementation（不外露），所以宿主自己声明一份
            implementation(libs.navigation.compose)
        }
    }
}
