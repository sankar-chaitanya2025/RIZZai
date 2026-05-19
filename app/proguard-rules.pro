# RizzAI ProGuard Rules

# Kotlin
-keepclassmembers class **$Companion { *; }
-keepclasseswithmembers class * { @kotlin.jvm.JvmStatic <methods>; }

# Gson — keep data classes used in API serialization
-keepattributes Signature
-keepattributes *Annotation*
-keep class sun.misc.Unsafe { *; }
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# ML Kit
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Room — keep entity and DAO classes
-keep class com.rizzai.app.db.** { *; }

# Keep the app's data classes from being obfuscated
-keep class com.rizzai.app.ChatMessage { *; }
-keep class com.rizzai.app.FlowCoordinator$Suggestion { *; }
-keep class com.rizzai.app.EdgeCaseResult { *; }

# Security Crypto
-keep class androidx.security.crypto.** { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Debugging — keep source file names in stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
