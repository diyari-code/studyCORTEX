# Keep kotlinx.serialization models & companions
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.studycortex.pro.domain.model.**$$serializer { *; }
-keepclassmembers class com.studycortex.pro.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.studycortex.pro.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities & database implementation
-keep class com.studycortex.pro.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# Keep Glance widget receiver & WorkManager worker
-keep class com.studycortex.pro.widget.** { *; }
-keep class com.studycortex.pro.worker.** { *; }
