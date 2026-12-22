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
    alias(libs.plugins.androidDynamicFeature) apply false
}

//== 发布聚合入口 ==========================================================
// 约定插件 `brick.publishing` 是**逐模块**生效的，所以每个库模块各有一组 publish 任务。
// 这里把它们收成两个根任务：不这么收，每次发布都要背一串 `:brick_xxx:publishAllPublicationsTo...`。

/**
 * 清空本地仓库目录。
 *
 * `build/maven-repo` 是**累积**目录：换过版本、改过 artifactId（比如从 `brick_foundation` 改成
 * `brick-foundation`）之后，旧坐标会一直躺在里面。而 `bundleCentralRepo` 是"把整个目录打成 zip
 * 上传"——不清空就会把废弃坐标一起发到 Central，而 Central 的坐标一旦发布就永久占用、删不掉，
 * 只能换名字。所以 bundle 这条路径上必须先清。
 *
 * 刻意不挂到 `publishLocalRepo` 上：本地验证时还想同时留着几个版本对照用。
 */
val cleanLocalRepo = tasks.register<Delete>("cleanLocalRepo") {
    group = "publishing"
    description = "清空 build/maven-repo（bundle 前自动执行，避免旧坐标进包）"
    delete(layout.buildDirectory.dir("maven-repo"))
}

// 子工程里的每个 publish 任务都排在清空之后：cleanLocalRepo 不在图里时这条约束不生效
subprojects {
    tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>().configureEach {
        mustRunAfter(cleanLocalRepo)
    }
}

/** 把所有打了 `brick.publishing` 的模块发到 `build/maven-repo`（本地验证用）。 */
tasks.register("publishLocalRepo") {
    group = "publishing"
    description = "把全部库模块发到 build/maven-repo（本地验证用）"
    // plugins.withId 是惰性回调：模块的 plugins{} 先跑还是后跑都能挂上
    subprojects.forEach { sub ->
        sub.plugins.withId("brick.publishing") {
            dependsOn(sub.tasks.matching { it.name == "publishAllPublicationsToLocalBuildRepository" })
        }
    }
}

/**
 * 打成 Maven Central Portal 可直接上传的 zip。
 *
 * 为什么是 zip 而不是直接推：Portal 现在只收 bundle（`POST /api/v1/publisher/upload`），
 * 这样 upload 是原子的、失败可以整包重传，不用在远端留下半套 staging 仓库。
 * 校验文件（md5/sha1/...）和 maven-metadata.xml 不进包：Central 自己会算、自己会建索引。
 */
tasks.register<Zip>("bundleCentralRepo") {
    group = "publishing"
    description = "把 build/maven-repo 打成 Maven Central Portal 可上传的 zip"
    // 先清空再发布：包里只会有当前版本、当前坐标
    dependsOn(cleanLocalRepo)
    dependsOn("publishLocalRepo")
    archiveFileName.set("brick-kmp-${providers.gradleProperty("brick.version").getOrElse("0.0.0")}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(layout.buildDirectory.dir("maven-repo")) {
        exclude("**/maven-metadata.xml*", "**/*.md5", "**/*.sha1", "**/*.sha256", "**/*.sha512")
    }
}
