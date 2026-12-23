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
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Member
import java.util.concurrent.ConcurrentHashMap

class LegacyMain : IXposedHookLoadPackage {

    /** Packages whose hooks installed with zero failures. Set only AFTER success. */
    private val hookedPackages = ConcurrentHashMap.newKeySet<String>()

    private val backend = object : HookBackend {
        override val apiLabel: String = "legacy-api82"

        override fun hookMethod(member: Member, interceptor: MethodInterceptor) {
            XposedBridge.hookMethod(member, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    var proceeded = false
                    val call = object : HookCall {
                        override val thisObject: Any? get() = param.thisObject
                        override val args: Array<Any?> get() = param.args ?: emptyArray()
                        override fun proceed(newArgs: Array<Any?>): Any? {
                            proceeded = true
                            return try {
                                XposedBridge.invokeOriginalMethod(param.method, param.thisObject, newArgs)
                            } catch (ite: InvocationTargetException) {
                                throw ite.targetException ?: ite
                            }
                        }
                    }
                    try {
                        param.result = interceptor.intercept(call)
                    } catch (t: Throwable) {
                        if (proceeded) {
                            // The original method already ran and threw: preserve its behavior.
                            param.throwable = t
                        } else {
                            // Our own hook failed before touching the original: log and leave
                            // param.result/throwable untouched so the framework runs it normally.
                            log("WARN", "hook", param.method.name, "${t.javaClass.simpleName}: ${t.message}")
                        }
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
        if (hookedPackages.contains(pkg)) return
        val lookup = lookup(pkg) as? ProfileLookup.Found ?: return
        val result = try {
            HookEngine.applyAll(pkg, lpparam.classLoader, lookup.profile, backend)
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "handleLoadPackage", "${t.javaClass.simpleName}: ${t.message}")
            return
        }
        if (result.isClean) {
            hookedPackages.add(pkg)
        } else {
            backend.log(
                "WARN", pkg, "handleLoadPackage",
                "${result.failed} hook group(s) failed; package stays retryable"
            )
        }
    }

    private fun lookup(pkg: String): ProfileLookup {
        val result = try {
            val prefs = XSharedPreferences(BuildConfig.APPLICATION_ID, ConfigStore.PREFS_NAME)
            prefs.makeWorldReadable()
            prefs.reload()
            resolveProfileLookup(prefs.getString(ConfigStore.KEY_CONFIG_JSON, null), pkg)
        } catch (t: Throwable) {
            ProfileLookup.Unavailable("${t.javaClass.simpleName}: ${t.message}")
        }
        if (result is ProfileLookup.Unavailable) {
            backend.log("WARN", pkg, "Config", "unavailable (${result.reason}); will retry on next callback")
        }
        return result
    }

    companion object {
        private const val TAG = "OpenDeviceMask"
    }
}
