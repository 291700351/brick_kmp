// 文件名即插件 id：brick.publishing
// 用法（库模块）：plugins { id("brick.publishing") }
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

plugins {
    // 内置插件也走 plugins DSL，IDE 能补全、依赖有来源可追踪
    `maven-publish`
}

group = "io.github.lee.brick.kmp"
version = providers.gradleProperty("brick.version").getOrElse("0.1.0")

// 产物名用连字符（brick-foundation / brick-foundation-jvm），源码目录保留下划线
val artifactName = name.replace('_', '-')

extensions.configure<PublishingExtension> {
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

    // configureEach 是惰性的：KMP 的 publications 在 afterEvaluate 里才建出来，
    // 用 configureEach 就不需要 afterEvaluate 包裹（老写法的问题）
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
