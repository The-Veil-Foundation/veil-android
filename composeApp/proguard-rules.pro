-keep class dev.yzewe.rynet.core.Native { *; }
-keepclassmembers class dev.local.veil.platform.NativePingSink {
    public void result(java.lang.String, int, java.lang.String);
}
-keepclassmembers class dev.local.veil.platform.NativeSpeedtestSink {
    public void progress(int, double, double);
    public void server(java.lang.String);
}
-keepclassmembers class dev.local.veil.platform.VeilVpnService {
    public boolean protect(int);
    public java.lang.String ownerPackage(boolean, java.lang.String, int, java.lang.String, int);
    public void onCoreExit(int, java.lang.String);
    public void onServerFailing();
    public void onKeepAlive(boolean);
}

-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class dev.local.veil.**$$serializer { *; }
-keepclassmembers class dev.local.veil.** { *** Companion; }
-keepclasseswithmembers class dev.local.veil.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Shizuku loads the UserService by class name and its Context constructor.
-keep class dev.local.veil.sharing.TetheringService { *; }
-keep class dev.local.veil.sharing.ITetheringService$* { *; }
