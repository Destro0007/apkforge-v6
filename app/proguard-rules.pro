# APKForge v2 ProGuard rules

# Keep Room entities
-keep class com.apkforge.v2.data.model.** { *; }

# Keep data classes used in Gson/JSON serialization
-keepclassmembers class com.apkforge.v2.data.model.** {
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
-keep class com.apkforge.v2.domain.github.** { *; }
-keep class com.apkforge.v2.domain.ai.** { *; }

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
