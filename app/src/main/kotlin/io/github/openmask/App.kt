package io.github.openmask

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.openmask.core.ConfigStore
import java.util.concurrent.CopyOnWriteArraySet

class App : Application() {

    fun interface ServiceListener {
        fun onServiceChanged(service: XposedService?)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        deviceContext = createDeviceProtectedStorageContext()
        registerXposedListener()
    }

    private fun registerXposedListener() {
        try {
            XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
                override fun onServiceBind(service: XposedService) {
                    xposedService = service
                    try {
                        ConfigStore.syncOnServiceBind(deviceContext, service)
                    } catch (_: Throwable) {
                        // Remote preferences may be unavailable on older privileges/builds
                    }
                    notifyListeners(service)
                }

                override fun onServiceDied(service: XposedService) {
                    if (xposedService === service) {
                        xposedService = null
                        notifyListeners(null)
                    }
                }
            })
        } catch (_: Throwable) {
            // Legacy Xposed API 82 or non-hooked launch: ignore cleanly
        }
    }

    private fun notifyListeners(service: XposedService?) {
        mainHandler.post {
            for (listener in listeners) {
                listener.onServiceChanged(service)
            }
        }
    }

    companion object {
        @Volatile
        lateinit var instance: App
            private set

        @Volatile
        lateinit var deviceContext: Context
            private set

        @Volatile
        var xposedService: XposedService? = null
            private set

        private val mainHandler = Handler(Looper.getMainLooper())
        private val listeners = CopyOnWriteArraySet<ServiceListener>()

        fun addServiceListener(listener: ServiceListener) {
            listeners.add(listener)
        }

        fun removeServiceListener(listener: ServiceListener) {
            listeners.remove(listener)
        }

        fun isUserUnlocked(context: Context = deviceContext): Boolean {
            val um = context.getSystemService(UserManager::class.java) ?: return true
            return um.isUserUnlocked
        }

        fun getActiveScope(): Set<String> {
            val service = xposedService ?: return emptySet()
            return try {
                service.scope.toSet()
            } catch (_: Throwable) {
                emptySet()
            }
        }

        fun getFrameworkSummary(): String {
            val service = xposedService ?: return "Not connected"
            return try {
                "${service.frameworkName} ${service.frameworkVersion} (API${service.apiVersion})"
            } catch (_: Throwable) {
                "Connected (unknown version)"
            }
        }
    }
}
