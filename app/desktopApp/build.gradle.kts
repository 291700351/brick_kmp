import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":app:shared"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "io.github.lee.kmp.apps.brick.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "io.github.lee.kmp.apps.brick"
            packageVersion = "1.0.0"
        }
        buildTypes.release.proguard {
            configurationFiles.from("proguard-rules.pro")
            // 如果之前没开压缩，这里就是它默认关闭的原因；开了才会走 R8
        }
    }
}
