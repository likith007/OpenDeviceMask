package io.github.likith007.opendevicemask.xposed

import android.util.Log
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.likith007.opendevicemask.BuildConfig
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.HookBackend
import io.github.likith007.opendevicemask.core.HookCall
import io.github.likith007.opendevicemask.core.MethodInterceptor
import io.github.likith007.opendevicemask.model.SpoofProfile
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Member
import java.util.concurrent.ConcurrentHashMap

class LegacyMain : IXposedHookLoadPackage {

    private val hookedPackages = ConcurrentHashMap.newKeySet<String>()

    private val backend = object : HookBackend {
        override val apiLabel: String = "legacy-api82"

        override fun hookMethod(member: Member, interceptor: MethodInterceptor) {
            XposedBridge.hookMethod(member, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val call = object : HookCall {
                        override val thisObject: Any? get() = param.thisObject
                        override val args: Array<Any?> get() = param.args ?: emptyArray()
                        override fun proceed(newArgs: Array<Any?>): Any? = try {
                            XposedBridge.invokeOriginalMethod(param.method, param.thisObject, newArgs)
                        } catch (ite: InvocationTargetException) {
                            throw ite.targetException ?: ite
                        }
                    }
                    try {
                        param.result = interceptor.intercept(call)
                    } catch (t: Throwable) {
                        param.throwable = t
                    }
                }
            })
        }

        override fun log(level: String, pkg: String, hook: String, detail: String) {
            val msg = "[$TAG][$level][$pkg] $hook: $detail"
            try {
                XposedBridge.log(msg)
            } catch (_: Throwable) {
                Log.i(TAG, msg)
            }
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val pkg = lpparam.packageName ?: return
        if (pkg == BuildConfig.APPLICATION_ID) return
        // Resolve the profile BEFORE marking the package as handled, so a
        // transient XSharedPreferences failure can be retried on the next
        // process start instead of silently disabling spoofing.
        if (hookedPackages.contains(pkg)) return
        val profile = resolveProfile(pkg) ?: return
        hookedPackages.add(pkg)
        HookEngine.applyAll(pkg, lpparam.classLoader, profile, backend)
    }

    private fun resolveProfile(pkg: String): SpoofProfile? {
        return try {
            val prefs = XSharedPreferences(BuildConfig.APPLICATION_ID, ConfigStore.PREFS_NAME)
            prefs.makeWorldReadable()
            prefs.reload()
            val raw = prefs.getString(ConfigStore.KEY_CONFIG_JSON, null)
            val config = ConfigStore.parseConfig(raw) ?: return null
            config.resolveProfileForPackage(pkg)
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "XSharedPrefs", "${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    companion object {
        private const val TAG = "OpenDeviceMask"
    }
}
