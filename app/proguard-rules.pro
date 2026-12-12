# Navigation SDK for Android 8.1.0 workaround for issue 586824094.
# Replace these rules when the Navigation SDK version changes.
-keep class com.google.android.libraries.navigation.internal.anr.av { *; }
-keepnames class * extends com.google.android.libraries.navigation.internal.anr.ba
