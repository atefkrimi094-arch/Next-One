# kotlinx.serialization keeps generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.blackleg.app.**$$serializer { *; }
-keepclassmembers class dev.blackleg.app.** { *** Companion; }
-keepclasseswithmembers class dev.blackleg.app.** { kotlinx.serialization.KSerializer serializer(...); }
