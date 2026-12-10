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

# Keep kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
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
