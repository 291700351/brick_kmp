# ---- Ktor 的 SPI：只被 ServiceLoader 反射引用，shrinker 看不见 ----
-keep class io.ktor.serialization.kotlinx.** { *; }
-keep class * implements io.ktor.serialization.kotlinx.KotlinxSerializationExtensionProvider { *; }

# ---- kotlinx.serialization：生成的 serializer 也是反射拿的 ----
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
# 自己的数据模型（ApiResponse / 各 feature 的 Api 模型都在这两个前缀下）
-keep,includedescriptorclasses class io.github.lee.** { *; }

# ---- Ktor 引擎与插件按名字创建 ----
-keep class io.ktor.client.engine.** { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
