# Masir proguard rules — keep wireguard crypto & JNI names
-keep class com.wireguard.crypto.** { *; }
-keep class com.wireguard.config.** { *; }
-keep class com.wireguard.android.backend.** { *; }
-keep class com.wireguard.android.backend.GoBackend$* { *; }
-dontwarn org.slf4j.**
