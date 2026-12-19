# Keep Firestore data models and Kotlin serialization classes
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.cloud.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
