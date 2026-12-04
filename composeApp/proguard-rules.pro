# R8 keep rules for the release build. The app has no reflection of its own, so this covers the
# libraries that do: kotlinx.serialization, MapLibre (JNI + style reflection), BRouter (route
# profiles are data, but the router classes are looked up by name in one place) and sqlite-jdbc
# (JNI driver loading by class name).

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ru.azimut.app.**$$serializer { *; }
-keepclassmembers class ru.azimut.app.** {
    *** Companion;
}
-keepclasseswithmembers class ru.azimut.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# MapLibre: native library and JNI entry points.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# BRouter is bundled as a jar; its profile parsing and router entry points are stable, keep them.
-keep class btools.** { *; }
-dontwarn btools.**

# sqlite-jdbc loads the driver and the native sqlite library by name.
-keep class org.sqlite.** { *; }
-dontwarn org.sqlite.**

# jSerialComm uses JNI callbacks.
-keep class com.fazecast.jSerialComm.** { *; }
-dontwarn com.fazecast.jSerialComm.**

# Kotlin coroutines internals that are reached via reflection in debug tooling.
-dontwarn kotlinx.coroutines.**
