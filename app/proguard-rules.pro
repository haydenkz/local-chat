# Keep annotations & inner classes for serialization and reflection.
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**

# kotlinx.serialization
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.llamacpp.mobile.**$$serializer { *; }
-keepclassmembers class com.llamacpp.mobile.** {
    *** Companion;
}

# Chaquopy
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
