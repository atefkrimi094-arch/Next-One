# kotlinx.serialization keeps generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.reconlab.app.**$$serializer { *; }
-keepclassmembers class dev.reconlab.app.** { *** Companion; }
-keepclasseswithmembers class dev.reconlab.app.** { kotlinx.serialization.KSerializer serializer(...); }
