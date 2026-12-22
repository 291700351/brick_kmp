// 文件名即插件 id：brick.publishing
// 用法（库模块）：plugins { id("brick.publishing") }
//
// 这条链路要满足的三件事：
// 1. `./gradlew publishLocalRepo` 之后，产物能直接在 build/maven-repo 当依赖用（本地先验，最快）；
// 2. GitHub Packages 一行命令能发（内部/私有依赖够用）；
// 3. Maven Central 的 Portal 需要一个 zip bundle，`./gradlew bundleCentralRepo` 直接产出。
// 三条路共用同一套 POM / sources / javadoc / 签名，不然"本地能跑、Central 打回"会反复发生。
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.plugins.signing.SigningExtension

plugins {
    // 内置插件也走 plugins DSL，IDE 能补全、依赖有来源可追踪
    `maven-publish`
    signing
}

group = "io.github.lee.brick.kmp"
version = providers.gradleProperty("brick.version").getOrElse("0.1.0")

/**
 * 产物 id 用连字符（`brick-foundation` / `brick-foundation-jvm`），源码目录保留下划线。
 *
 * **不能靠 `artifactId.replace(...)`**：`publications.configureEach { }` 里拿到的 `artifactId` 还是 null
 * （KMP 在 afterEvaluate 才填默认值），赋值会被后来的默认值覆盖，看起来改了、其实没改——
 * 老写法就是这么静默失效的，产物一直叫 `brick_foundation`。
 * 这里改成从 publication 名字反推，值在发布前就定死，不依赖谁先谁后。
 */
val artifactName = project.name.replace('_', '-')

/**
 * `kotlinMultiplatform` 是根 publication（artifactId = 工程名），其余按 KMP 惯例加 target 后缀。
 *
 * 名字要**自己算**，不能读当前 artifactId：KMP 是在 afterEvaluate 里才给各 target publication
 * 填默认 artifactId 的，任何更早的赋值都会被它盖掉。
 */
fun brickArtifactId(publicationName: String): String {
    if (publicationName == "kotlinMultiplatform") return artifactName
    // AGP 的 android publication 名字有三种可能（android / release / androidRelease），
    // 统一收敛成 `-android`：消费者看到 `brick-foundation-android` 才知道该用哪个。
    // 代价是"同时发 release + debug"会撞 id——本来就只发 release。
    val variant = publicationName.removeSuffix("Release").removeSuffix("Debug")
    val target = if (variant.isBlank() || variant == "release" || variant == "debug") "android" else variant
    // KMP 生态的坐标是 `-wasm-js`（见 org.jetbrains.compose.ui:ui-wasm-js），
    // 直接 lowercase 会得到 `-wasmjs`，消费者照惯例写坐标就 404
    return if (target == "wasmJs") "$artifactName-wasm-js" else "$artifactName-${target.lowercase()}"
}

val scmHome = "https://github.com/291700351/brick_kmp"

//== javadoc 产物 ==========================================================
// Maven Central 要求每个 jar 产物配 `-sources.jar` 和 `-javadoc.jar`
// （sources 在各模块的 `jvm { withSourcesJar() }` 里开，包一层不能靠约定插件代劳）。
//
// 为什么不用 Dokka：它只为产出一个 HTML 索引，就要给构建再加一整套插件下载和配置；
// 而 Central 校验的是"产物在不在"，不数里面有几页 HTML。
// 为什么内容放 manifest 而不是塞一个 README.txt：Jar 的 `from(...)` 需要一个真实文件，
// 生成它就得挂一个 `doLast { 写文件 }` 的辅助任务——那正是 configuration cache 不接受的写法。
// manifest 里写清"文档在 -sources.jar / 仓库 README"，比一个空 jar 诚实，也不破坏 CC。
//
// **每个 publication 一份、文件名带 artifactId**：签名任务会把 `.asc` 写在产物旁边，
// 多个 publication 共用同一个 jar 文件时，两个 Sign 任务就会抢同一个 `*.jar.asc`。
fun javadocJarFor(pubName: String) = tasks.register<Jar>("${pubName}JavadocJar") {
    group = "publishing"
    description = "javadoc 产物（Maven Central 要求每个 jar 配一份；本库文档以源码 KDoc 为准）"
    archiveBaseName.set(brickArtifactId(pubName))
    archiveClassifier.set("javadoc")
    destinationDirectory.set(layout.buildDirectory.dir("brick-javadoc"))
    manifest.attributes(
        mapOf(
            "Implementation-Title" to brickArtifactId(pubName),
            "Brick-Docs" to "API 文档见同版本的 -sources.jar，或 $scmHome",
        ),
    )
}

//== 仓库 ==================================================================
extensions.configure<PublishingExtension> {
    repositories {
        // 默认目标：本地验证。publish 之后产物在 build/maven-repo，
        // 别的工程 `maven { url = uri(".../build/maven-repo") }` 就能当依赖用
        maven {
            name = "localBuild"
            url = rootProject.layout.buildDirectory.dir("maven-repo").get().asFile.toURI()
        }

        // GitHub Packages：内部/私有依赖，认证用 PAT（write:packages）
        val publishGithub = providers.gradleProperty("brick.repo.github").orNull?.toBoolean() ?: false
        if (publishGithub) {
            maven {
                name = "github"
                url = uri("https://maven.pkg.github.com/291700351/brick_kmp")
                credentials {
                    username = providers.gradleProperty("brick.repo.username").orNull ?: "291700351"
                    password = providers.gradleProperty("brick.repo.password").orNull
                        ?: providers.environmentVariable("GITHUB_TOKEN").orNull
                }
            }
        }

        // 任意 Maven 仓库（自建 Nexus、公司私服）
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

    // artifactId 必须放在 afterEvaluate 里改：KMP 给 target publication 填默认 artifactId 也是
    // 在 afterEvaluate 做的，任何更早的赋值都会被它盖掉。本插件在模块的 plugins{} 里排
    // kotlinMultiplatform 之后，所以这里的赋值是最后一步。
    // 用 configureEach 而不是逐个取：publications 可能晚于本行出现。
    afterEvaluate {
        publications.withType<MavenPublication>().configureEach {
            artifactId = brickArtifactId(name)
        }
    }

    publications.withType<MavenPublication>().configureEach {

        // 每个 publication 都挂 javadoc：Central 是**逐个产物**校验"有没有 -javadoc.jar"的，
        // 根 publication 那个 metadata jar 也算一个。按 target 挑挑拣拣最容易漏，
        // 而多挂一份几百字节的说明文件没有任何代价。
        artifact(javadocJarFor(name))

        pom {
            name.set(artifactName)
            description.set("Brick KMP · $artifactName：Kotlin Multiplatform 基础库")
            url.set(scmHome)
            licenses {
                license {
                    name.set("MIT License")
                    url.set("$scmHome/blob/master/LICENSE")
                }
            }
            // Central 强校验：没有 developers 段会被直接打回
            developers {
                developer {
                    id.set("291700351")
                    name.set("Ice Lee")
                    url.set(scmHome)
                }
            }
            scm {
                url.set(scmHome)
                connection.set("scm:git:$scmHome.git")
                developerConnection.set("scm:git:ssh://git@github.com/291700351/brick_kmp.git")
            }
        }
    }
}

//== 签名 ==================================================================
// Central 强制要求每个产物带 `.asc`。密钥只从属性/环境变量来，绝不写进仓库；
// 本地不发 Central 时不配密钥也能正常 publish（否则每个第一次 clone 的人都编不过）。
val signingKey = providers.gradleProperty("brick.signing.key").orNull
    ?: providers.environmentVariable("BRICK_SIGNING_KEY").orNull
val signingPassword = providers.gradleProperty("brick.signing.password").orNull
    ?: providers.environmentVariable("BRICK_SIGNING_PASSWORD").orNull

if (signingKey.isNullOrBlank()) {
    logger.lifecycle(
        "brick.publishing: 未配置签名密钥，产物不带 .asc。" +
            "要发 Maven Central 请设置 brick.signing.key / brick.signing.password" +
            "（或 BRICK_SIGNING_KEY / BRICK_SIGNING_PASSWORD）。",
    )
} else {
    extensions.configure<SigningExtension> {
        // 密码必须给空串而不是 null：null 会让 useInMemoryPgpKeys 建不出 signatory（运行时才报
        // "No configured signatory"），无口令的密钥是最常见的情况
        useInMemoryPgpKeys(signingKey, signingPassword ?: "")
        // 传 publications 容器而不是逐个签名：publications 是后面才建出来的
        sign(the<PublishingExtension>().publications)
    }
}

// SNAPSHOT 可以发本地/私服，Central 不接受
if (version.toString().endsWith("-SNAPSHOT")) {
    logger.lifecycle("brick.publishing: 当前是 SNAPSHOT 版本（$version），只能发本地或私服，不能上 Maven Central。")
}
