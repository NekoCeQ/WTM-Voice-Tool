# Keep annotations, generics signature & stacktrace line numbers
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable

# Keep @androidx.annotation.Keep annotated classes/members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# Keep Shizuku UserService and AIDL interfaces
-keep class com.wtmt.voicechanger.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }

# Keep standalone Wireless ADB offline daemon entrypoints invoked via app_process
-keep class com.wtmt.voicechanger.adb.AdbDaemonMain { *; }
-keep class com.wtmt.voicechanger.adb.AdbDaemonServer { *; }
-keep class com.wtmt.voicechanger.adb.AdbDaemonProtocol { *; }

# Keep JNI native audio bridge
-keep class com.wtmt.voicechanger.fmod.NativeAudioBridge { *; }

# Keep libsu
-keep class com.topjohnwu.superuser.** { *; }

# Keep libadb-android & pure-Java spake2-java (Wireless ADB TLS/SPAKE2 pairing)
-keep class io.github.muntashirakon.adb.** { *; }
-keep class io.github.muntashirakon.crypto.spake2.** { *; }
-dontwarn io.github.muntashirakon.**

# Keep Conscrypt (JNI callbacks & JCA Security Provider reflection)
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**

# Keep BouncyCastle (X.509 cert generation & JCA provider reflection)
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.openssl.** { *; }
-keep class org.bouncycastle.cert.** { *; }
-dontwarn org.bouncycastle.**

# Suppress benign R8 warnings from Haze
-dontwarn dev.chrisbanes.haze.**

# Suppress benign R8 warnings from OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**

# Keep kotlinx.serialization
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.wtmt.voicechanger.**$$serializer { *; }
-keepclassmembers class com.wtmt.voicechanger.** {
    *** Companion;
}
-keepclasseswithmembers class com.wtmt.voicechanger.** {
    kotlinx.serialization.KSerializer serializer(...);
}
