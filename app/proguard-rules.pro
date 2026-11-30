# Keep ML Kit bundled barcode scanner classes and native JNI hooks
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.mlkit.vision.common.** { *; }
-keep class com.google.android.libraries.barhopper.** { *; }
-dontwarn com.google.mlkit.**

# Keep CameraX Camera2 implementation classes referenced via reflection/metadata
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class androidx.camera.core.** { *; }
-keepclassmembers class * implements androidx.camera.core.impl.Config$Option { *; }

# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lumascan.scanner.model.**$$serializer { *; }
-keepclassmembers class com.lumascan.scanner.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.lumascan.scanner.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room Database, Entities, DAOs, and generated _Impl classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.Dao *;
}
-dontwarn androidx.room.**

# OkHttp optional platform annotations
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
