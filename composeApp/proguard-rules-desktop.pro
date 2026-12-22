# Desktop-specific ProGuard rules (applied on top of Compose Multiplatform's default rules)

# JNA
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure { *; }
-dontwarn com.sun.jna.**

# UniFFI generated bindings
-keep class uniffi.** { *; }
-keepclassmembers class uniffi.** { *; }

# SQLite JDBC (loaded reflectively via java.sql.DriverManager / ServiceLoader)
-keep class org.sqlite.** { *; }
-keepclassmembers class org.sqlite.** { *; }
-dontwarn org.sqlite.**
-dontwarn org.slf4j.**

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

# Keep Desktop main entry point
-keep class org.sipster.MainKt {
    public static void main(java.lang.String[]);
}

# Ignore optional JDK/tooling references in desktop dependencies
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.graalvm.**
-dontwarn com.google.errorprone.**
