# Preserve Xposed / LSPatch Module Entry Point
-keep class com.example.xposed.AetherVoxHookEntry { *; }
-keep class * implements de.robv.android.xposed.IXposedHookLoadPackage { *; }
-keep class * extends de.robv.android.xposed.XC_MethodHook { *; }

# Preserve DSP Engine & Cross-Process IPC Provider
-keep class com.example.ipc.VoiceConfigProvider { *; }
-keep class com.example.ipc.AetherVoxContract { *; }
-keep class com.example.dsp.** { *; }

-dontwarn de.robv.android.xposed.**
