import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":apps:notes:shared"))

    implementation(libs.compose.ui)
    // 桌面上的 Dispatchers.Main 由它提供，缺了在 main() 里会 "Module with the Main dispatcher had failed to initialize"
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "io.github.lee.kmp.apps.notes.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "io.github.lee.kmp.apps.notes"
            packageVersion = "1.0.0"
        }
    }
}
