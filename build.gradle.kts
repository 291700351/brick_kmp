import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.ktor) apply false
    alias(libs.plugins.androidLint) apply false
    alias(libs.plugins.kotlinSerialization) apply false
}

//== 发布约定 ============================================================
// 只对 packages/ 下的 brick_* 生效；app / core / server 不发布。
// 产物名用连字符（brick-foundation / brick-foundation-jvm），源码目录保留下划线。
subprojects {
    if (!name.startsWith("brick_")) return@subprojects

    apply(plugin = "maven-publish")
    group = "io.github.lee.brick.kmp"
    version = providers.gradleProperty("brick.version").getOrElse("0.1.0")

    val artifactName = name.replace('_', '-')

    afterEvaluate {
        extensions.findByType<PublishingExtension>()?.run {
            repositories {
                // 本地验证：./gradlew publish 之后产物在 build/maven-repo，可以直接当依赖用
                maven {
                    name = "localBuild"
                    url = rootProject.layout.buildDirectory.dir("maven-repo").get().asFile.toURI()
                }
                // 远程仓库按需开启，凭证一律走属性/环境变量，绝不进仓库：
                //   ./gradlew publish -Pbrick.repo.url=https://maven.pkg.github.com/OWNER/REPO \
                //       -Pbrick.repo.username=... -Pbrick.repo.password=$TOKEN
                val remote = providers.gradleProperty("brick.repo.url").orNull
                if (remote != null) {
                    maven {
                        name = "remote"
                        url = uri(remote)
                        credentials {
                            username = providers.gradleProperty("brick.repo.username").orNull
                            password = providers.gradleProperty("brick.repo.password").orNull
                        }
                    }
                }
            }
            publications.withType<MavenPublication>().configureEach {
                artifactId = artifactId?.replace(name, artifactName)
                pom {
                    name.set(artifactName)
                    description.set("Brick KMP · $artifactName")
                    url.set("https://github.com/291700351/brick_kmp")
                    licenses {
                        license {
                            name.set("MIT License")
                            url.set("https://github.com/291700351/brick_kmp/blob/master/LICENSE")
                        }
                    }
                    scm {
                        url.set("https://github.com/291700351/brick_kmp")
                        connection.set("scm:git:https://github.com/291700351/brick_kmp.git")
                    }
                }
            }
        }
    }
}
