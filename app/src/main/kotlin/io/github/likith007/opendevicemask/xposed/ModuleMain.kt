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
import io.github.likith007.opendevicemask.model.SpoofProfile
import java.lang.reflect.Executable
import java.lang.reflect.Member
import java.util.concurrent.ConcurrentHashMap

class ModuleMain : XposedModule() {

    private val loadedPackages = ConcurrentHashMap.newKeySet<String>()
    private val readyPackages = ConcurrentHashMap.newKeySet<String>()

    private val backend = object : HookBackend {
        override val apiLabel: String = "libxposed"

        override fun hookMethod(member: Member, interceptor: MethodInterceptor) {
            val executable = member as? Executable ?: return
            hook(executable).intercept(XposedInterface.Hooker { chain ->
                val argsArray = chain.args.toTypedArray()
                val call = object : HookCall {
                    override val thisObject: Any? get() = chain.thisObject
                    override val args: Array<Any?> get() = argsArray
                    override fun proceed(newArgs: Array<Any?>): Any? =
                        if (newArgs === argsArray) chain.proceed() else chain.proceed(newArgs)
                }
                interceptor.intercept(call)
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
        val profile = resolveProfile(pkg) ?: return
        try {
            if (loadedPackages.add(pkg)) {
                HookEngine.applyEarlyBuildFields(pkg, profile, backend)
            }
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "onPackageLoaded", "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        val pkg = param.packageName
        if (pkg == BuildConfig.APPLICATION_ID) return
        // Only claim the package once a profile was resolved AND hooks were
        // attempted, so a transient config/prefs failure can be retried on a
        // later callback instead of skipping spoofing for this process forever.
        if (readyPackages.contains(pkg)) return
        val profile = resolveProfile(pkg) ?: return
        val needEarly = !loadedPackages.contains(pkg)
        readyPackages.add(pkg)
        HookEngine.applyAll(pkg, param.classLoader, profile, backend, applyEarlyBuild = needEarly)
    }

    private fun resolveProfile(pkg: String): SpoofProfile? {
        return try {
            val prefs = getRemotePreferences(ConfigStore.PREFS_NAME)
            val raw = prefs.getString(ConfigStore.KEY_CONFIG_JSON, null)
            val config = ConfigStore.parseConfig(raw) ?: return null
            config.resolveProfileForPackage(pkg)
        } catch (t: Throwable) {
            backend.log("WARN", pkg, "RemotePrefs", "${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    companion object {
        private const val TAG = "OpenDeviceMask"
    }
}
