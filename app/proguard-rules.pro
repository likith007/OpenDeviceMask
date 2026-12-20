-dontwarn io.github.libxposed.annotation.**
-dontwarn de.robv.android.xposed.**
-adaptresourcefilecontents META-INF/xposed/java_init.list

# Preserve modern libxposed & legacy Xposed entry points
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule { public <init>(); }
-keep class * implements de.robv.android.xposed.IXposedHookLoadPackage { public <init>(); }

# Preserve hook engine, adapters, widget receiver, and enum names used for JSON persistence
-keep class io.github.openmask.xposed.** { *; }
-keep class io.github.openmask.core.HookCall { *; }
-keep class io.github.openmask.core.HookBackend { *; }
-keep class io.github.openmask.core.MethodInterceptor { *; }
-keep class io.github.openmask.ui.tools.MaskWidgetProvider { *; }
-keepclassmembers enum io.github.openmask.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
