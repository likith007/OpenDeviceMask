package io.github.likith007.opendevicemask.xposed

import android.util.Log
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.likith007.opendevicemask.BuildConfig
import io.github.likith007.opendevicemask.core.ConfigStore
import io.github.likith007.opendevicemask.core.HookBackend
import io.github.likith007.opendevicemask.core.HookCall
import io.github.likith007.opendevicemask.core.MethodInterceptor
import java.lang.reflect.Executable
import java.lang.reflect.Member
import java.util.concurrent.ConcurrentHashMap

class ModuleMain : XposedModule() {

    /** Packages whose early Build.* fields were applied successfully. */
    private val loadedPackages = ConcurrentHashMap.newKeySet<String>()

    /** Packages whose hooks installed with zero failures. Set only AFTER success. */
    private val readyPackages = ConcurrentHashMap.newKeySet<String>()

    private val backend = object : HookBackend {
        override val apiLabel: String = "libxposed"

        override fun hookMethod(member: Member, interceptor: MethodInterceptor) {
            val executable = member as? Executable ?: return
            hook(executable).intercept(XposedInterface.Hooker { chain ->
                val argsArray = chain.args.toTypedArray()
                var proceeded = false
                val call = object : HookCall {
                    override val thisObject: Any? get() = chain.thisObject
                    override val args: Array<Any?> get() = argsArray
                    override fun proceed(newArgs: Array<Any?>): Any? {
                        proceeded = true
                        return if (newArgs === argsArray) chain.proceed() else chain.proceed(newArgs)
                    }
                }
                try {
                    interceptor.intercept(call)
                } catch (t: Throwable) {
                    if (proceeded) throw t
                    // A bug in our own value provider must not crash or alter the original app call.
                    log("WARN", "hook", executable.name, "${t.javaClass.simpleName}: ${t.message}")
                    chain.proceed()
                }
            })
        }

        override fun log(level: String, pkg: String, hook: String, detail: String) {
            val priority = when (level) {
                "ERROR" -> Log.ERROR
                "WARN" -> Log.WARN
                else -> Log.INFO
            }
            val msg = "[$pkg] $hook: $detail"
            try {
                this@ModuleMain.log(priority, TAG, msg)
            } catch (_: Throwable) {
                Log.println(priority, TAG, msg)
            }
        }
    }

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        val pkg = param.packageName
        if (pkg == BuildConfig.APPLICATION_ID) return
        if (loadedPackages.contains(pkg)) return
        val lookup = lookup(pkg) as? ProfileLookup.Found ?: return
        try {
            HookEngine.applyEarlyBuildFields(pkg, lookup.profile, backend)
            loadedPackages.add(pkg)
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "onPackageLoaded", "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        val pkg = param.packageName
        if (pkg == BuildConfig.APPLICATION_ID) return
        // Only claim the package once a profile was resolved AND hooks were
        // attempted; failed groups stay retryable on a later callback.
        if (readyPackages.contains(pkg)) return
        val lookup = lookup(pkg) as? ProfileLookup.Found ?: return
        val needEarly = !loadedPackages.contains(pkg)
        val result = try {
            HookEngine.applyAll(
                pkg, param.classLoader, lookup.profile, backend, applyEarlyBuild = needEarly
            )
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "onPackageReady", "${t.javaClass.simpleName}: ${t.message}")
            return
        }
        if (result.isClean) {
            readyPackages.add(pkg)
            loadedPackages.add(pkg)
        } else {
            backend.log(
                "WARN", pkg, "onPackageReady",
                "${result.failed} hook group(s) failed; package stays retryable"
            )
        }
    }

    private fun lookup(pkg: String): ProfileLookup {
        val result = try {
            val prefs = getRemotePreferences(ConfigStore.PREFS_NAME)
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
