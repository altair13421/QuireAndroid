# Generic Android ProGuard rules
-dontwarn org.slf4j.impl.**
-dontwarn javax.naming.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.quire.reader.**$$serializer { *; }
-keepclassmembers class com.quire.reader.** {
    *** Companion;
}
-keepclasseswithmembers class com.quire.reader.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# Jsoup
-dontwarn org.jsoup.**
-keep class org.jsoup.** { *; }
