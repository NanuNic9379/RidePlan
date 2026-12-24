# The libraries (MapLibre, Compose) already ship their own rules.
# Readable error messages in beta crashes.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
# No obfuscation: the source code is public and Play Protect distrusts obfuscated apps
# that install updates. Shrinking stays on.
-dontobfuscate
# secp256k1-kmp finds its native loader by reflection (Nostr signatures, #3).
-keep class fr.acinq.secp256k1.** { *; }
# Vosk (#227) calls its native library through JNA, which binds Java classes by reflection.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
# The widget buttons (#916): Glance builds an ActionCallback with `getDeclaredConstructor().newInstance()` from its class
# name. Glance's own rule keeps the class but not its constructor, and R8 removed it ("Filled up" did nothing, a
# NoSuchMethodException the rider never saw). Keep the no-argument constructor of every callback.
-keepclassmembers class * extends androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
