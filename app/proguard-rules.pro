# RedmiWatch Nav CoPilot — ProGuard / R8 Keep Rules (Release .aab)
# Package: com.redmiwatch.navcopilot

# Keep AIDL interfaces for Waze Mod / WYN Data API
-keep class com.wazemod.api.** { *; }
-keep interface com.wazemod.api.** { *; }

# Keep MapLibre Native SDK & JNI callbacks
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# Keep Room entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Keep Health Connect client models
-keep class androidx.health.connect.client.** { *; }
-dontwarn androidx.health.connect.client.**

# Keep Kotlin Coroutines & Serialization metadata
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers class * {
    volatile <fields>;
}
