import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

dependencies {
    implementation(project(":apps:notes:shared"))

    implementation(libs.androidx.activity.compose)

    // androidContext()：把 Context 注册进容器，以后 DataStore / Room 直接 get() 就行
    implementation(libs.koin.android)
    // @Preview 里临时套 KoinApplication 用；正式运行走 AppApplication，不需要这行也能跑
    implementation(libs.koin.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "io.github.lee.kmp.apps.notes"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.lee.kmp.apps.notes"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests {
            // Compose Preview（@Preview / Studio 预览）要编译后的 Android 资源来解析 theme 与布局。
            // 不写这条，AGP 9 的 `generate<Variant>ComposePreviewRunfiles` 在建任务时就抛
            // "Android resources are excluded from unit tests ... Compose Preview requires compiled
            // Android resources"，表现是 Android Studio 同步阶段直接
            // "Unable to warm-up Gradle task model"，整个项目连不上 Gradle。
            isIncludeAndroidResources = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

/**
 * 给**所有变体**打开单元测试（host test）。
 *
 * 为什么必须写：AGP 9 默认只在 debug 上开单元测试，release 是关的；而 Compose Preview 的
 * `generate<Variant>ComposePreviewRunfiles` 任务要求单元测试开着——它靠单元测试产出的资源 APK
 * 喂 Layoutlib。release 关着的时候，任务**创建阶段**就抛异常：
 *
 *   Compose Preview failed for ':app:androidApp' (variant 'release'):
 *   Unit tests are disabled for this variant (enableUnitTest = false in beforeVariants)
 *
 * 只要有人 realize 任务容器（IDE 同步预热模型、`./gradlew tasks`），Android Studio 就直接
 * "Unable to warm-up Gradle task model"，整个工程连不上 Gradle。
 *
 * 为什么是 `hostTests[...]` 而不是 `variant.enableUnitTest`：AGP 9 把 `VariantBuilder.enableUnitTest`
 * 标成了 HIDDEN 级弃用（`javap` 还看得到，Kotlin 编译直接报 Unresolved reference），
 * 替代品是按类型索引的 host test。`"UnitTest"` 就是 `HostTestBuilder.UNIT_TEST_TYPE` 的值。
 *
 * 另外 `testOptions.unitTests.isIncludeAndroidResources = true` 也要有（见上面 android {} 里那条），
 * 否则同一条任务会以 "Android resources are excluded from unit tests" 报错。
 */
androidComponents {
    beforeVariants(selector().all()) { variant ->
        variant.hostTests["UnitTest"]?.enable = true
    }
}
