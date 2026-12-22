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
    dependsOn("publishLocalRepo")
    archiveFileName.set("brick-kmp-${providers.gradleProperty("brick.version").getOrElse("0.0.0")}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(layout.buildDirectory.dir("maven-repo")) {
        exclude("**/maven-metadata.xml*", "**/*.md5", "**/*.sha1", "**/*.sha256", "**/*.sha512")
    }
}
