# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ---- Ktor 的 SPI：只被 ServiceLoader 反射引用，shrinker 看不见 ----
# 现在 isMinifyEnabled = false，这段规则在打开 release 压缩那天才生效；
# 桌面端（app/desktopApp/proguard-rules.pro）已经有同一份，成因见根 README「发布」之前的说明。
-keep class io.ktor.serialization.kotlinx.** { *; }
-keep class * implements io.ktor.serialization.kotlinx.KotlinxSerializationExtensionProvider { *; }

# ---- kotlinx.serialization：生成的 serializer 也是反射拿的 ----
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- Ktor 引擎按类名创建（OkHttp / Js 都是在运行时拼出来的）----
-keep class io.ktor.client.engine.** { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
