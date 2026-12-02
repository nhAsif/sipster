# JNA
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure { *; }
-dontwarn com.sun.jna.**
-dontwarn java.awt.**

# UniFFI generated bindings
-keep class uniffi.** { *; }
-keepclassmembers class uniffi.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class org.sipster.**$$serializer { *; }
-keepclassmembers class org.sipster.** {
    *** Companion;
}
-keepclasseswithmembers class org.sipster.** {
    kotlinx.serialization.KSerializer serializer(...);
}
