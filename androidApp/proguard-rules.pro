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
