-keep class dev.yzewe.rynet.core.Native { *; }
-keepclassmembers class org.veil.platform.NativePingSink {
    public void result(java.lang.String, int, java.lang.String);
}
-keepclassmembers class org.veil.platform.NativeSpeedtestSink {
    public void progress(int, double, double);
    public void server(java.lang.String);
}
-keepclassmembers class org.veil.platform.VeilVpnService {
    public boolean protect(int);
    public java.lang.String ownerPackage(boolean, java.lang.String, int, java.lang.String, int);
    public void onCoreExit(int, java.lang.String);
    public void onServerFailing();
    public void onKeepAlive(boolean);
}

-keepattributes *Annotation*, InnerClasses, Signature
-keep,includedescriptorclasses class org.veil.**$$serializer { *; }
-keepclassmembers class org.veil.** { *** Companion; }
-keepclasseswithmembers class org.veil.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Shizuku loads the UserService by class name and its Context constructor.
-keep class org.veil.sharing.TetheringService { *; }
-keep class org.veil.sharing.ITetheringService$* { *; }
