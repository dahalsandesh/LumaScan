# Keep ML Kit / Firebase ComponentRegistrars and their no-arg constructors under R8 Full Mode
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.libraries.barhopper.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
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
-keep class com.lumascan.scanner.contract.** { *; }

# OkHttp optional platform annotations
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
