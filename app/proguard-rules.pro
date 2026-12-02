# APKForge v6 ProGuard rules

# Keep Room entities
-keep class com.apkforge.v6.data.model.** { *; }

# Keep data classes used in Gson/JSON serialization
-keepclassmembers class com.apkforge.v6.data.model.** {
    public <init>(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Kotlin coroutines
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# Compose
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.**

# Keystore / Security
-keep class androidx.security.crypto.** { *; }

# Keep GitHub and AI response data classes
-keep class com.apkforge.v6.domain.github.** { *; }
-keep class com.apkforge.v6.domain.ai.** { *; }

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep line numbers for crash reports
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*
-renamesourcefileattribute SourceFile

# Room-generated code and DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Dao interface * { *; }

# Rich text / markdown renderer (reflection-based parsers)
-dontwarn com.halilibo.**
-keep class org.commonmark.** { *; }
-dontwarn org.commonmark.**

# Tink (used by androidx.security.crypto)
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-keep class com.google.crypto.tink.** { *; }

# Tink optional dependencies (not used on Android)
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
