-keep,includedescriptorclasses class org.rustls.platformverifier.** { *; }
-keep class net.nosial.socialapp.platform.AndroidPlatformBridge { *; }
-keep class net.nosial.socialapp.AppHolder { *; }
-keep class net.nosial.socialapp.NotificationCatchUpJobService { *; }
-keep class net.nosial.socialapp.UnifiedPushReceiver { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class * extends com.sun.jna.Structure { *; }
-keep class * extends com.sun.jna.Callback { *; }
-keepclasseswithmembers class * {
    native <methods>;
}
-keep class uniffi.socialapp_core.** { *; }
-dontwarn java.awt.**
-dontwarn javax.swing.**
-dontwarn javax.sound.**
-dontwarn java.beans.**
-dontwarn org.slf4j.**
