-dontwarn io.github.libxposed.annotation.**
-dontwarn io.github.libxposed.service.**
-dontwarn de.robv.android.xposed.**
-adaptresourcefilecontents META-INF/xposed/java_init.list

# Preserve modern libxposed & legacy Xposed entry points
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule { public <init>(); }
-keep class * implements de.robv.android.xposed.IXposedHookLoadPackage { public <init>(); }

# Preserve hook engine, adapters, widget receiver, and enum names used for JSON persistence
-keep class io.github.likith007.opendevicemask.xposed.** { *; }
-keep class io.github.likith007.opendevicemask.core.HookCall { *; }
-keep class io.github.likith007.opendevicemask.core.HookBackend { *; }
-keep class io.github.likith007.opendevicemask.core.MethodInterceptor { *; }
-keep class io.github.likith007.opendevicemask.ui.tools.MaskWidgetProvider { *; }
-keep class io.github.likith007.opendevicemask.model.** { *; }
