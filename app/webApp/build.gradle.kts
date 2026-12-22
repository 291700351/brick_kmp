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
            implementation(project(":app:shared"))

            implementation(libs.compose.ui)

            // `App(onNavHostReady = { it.bindToBrowserNavigation() })` 的 lambda 参数类型是 NavController，
            // 而 :app:shared 里的 navigation 是 implementation（不对外暴露），所以这里要自己声明一份
            implementation(libs.navigation.compose)
        }
    }
}
