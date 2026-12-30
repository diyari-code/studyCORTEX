# Preserve attributes required by kotlinx.serialization & Room under R8 full mode
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-dontnote kotlinx.serialization.AnnotationsKt

# Official kotlinx.serialization R8 keep rules
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    <init>(int, **, kotlinx.serialization.internal.SerializationConstructorMarker);
}

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Explicit keep for all StudyCORTEX domain models & generated serializers
-keep class com.studycortex.pro.domain.model.** { *; }
-keep,includedescriptorclasses class com.studycortex.pro.domain.model.**$$serializer { *; }

# Keep Room entities, DAO implementations & database class
-keep class com.studycortex.pro.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * implements com.studycortex.pro.data.local.StudyCortexDao { *; }
-keep @androidx.room.Entity class * { *; }

# Keep Glance widget receiver & WorkManager worker
-keep class com.studycortex.pro.widget.** { *; }
-keep class com.studycortex.pro.worker.** { *; }

# Keep in-app auto-updater models, receivers & generated serializers
-keep class com.studycortex.pro.data.update.** { *; }
-keep,includedescriptorclasses class com.studycortex.pro.data.update.**$$serializer { *; }

# Keep offline JLaTeXMath engine, font XML mappings & Greek symbol registrations under R8
-keep class ru.noties.jlatexmath.** { *; }
-keep class org.scilab.forge.jlatexmath.** { *; }
-dontwarn org.scilab.forge.jlatexmath.**
-dontwarn ru.noties.jlatexmath.**
