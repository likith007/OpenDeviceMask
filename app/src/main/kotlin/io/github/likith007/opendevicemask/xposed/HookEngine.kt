package io.github.likith007.opendevicemask.xposed

import android.content.ContentResolver
import android.content.Context
import android.media.MediaDrm
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.TelephonyManager
import android.webkit.WebSettings
import android.webkit.WebView
import io.github.likith007.opendevicemask.core.HookBackend
import io.github.likith007.opendevicemask.core.MethodInterceptor
import io.github.likith007.opendevicemask.core.Randomizer
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.net.NetworkInterface
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

object HookEngine {

    private val hookedSignatures = ConcurrentHashMap.newKeySet<String>()
    private val hookedWebSettingsClasses = ConcurrentHashMap.newKeySet<String>()

    private val euiccFeatures = setOf(
        "android.hardware.telephony.euicc",
        "android.hardware.telephony.euicc.mep"
    )

    fun applyEarlyBuildFields(
        pkg: String,
        profile: SpoofProfile,
        backend: HookBackend
    ) {
        val updates = linkedMapOf<String, String?>()
        updates["BRAND"] = profile.activeValue(FieldKey.BRAND)
        updates["MANUFACTURER"] = profile.activeValue(FieldKey.MANUFACTURER)
        updates["MODEL"] = profile.activeValue(FieldKey.MODEL)
        updates["DEVICE"] = profile.activeValue(FieldKey.DEVICE)
        updates["PRODUCT"] = profile.activeValue(FieldKey.PRODUCT)
        updates["DISPLAY"] = profile.activeValue(FieldKey.DISPLAY_ID)
        updates["ID"] = profile.activeValue(FieldKey.BUILD_ID)
        updates["FINGERPRINT"] = profile.activeValue(FieldKey.FINGERPRINT)
        updates["HARDWARE"] = profile.activeValue(FieldKey.HARDWARE)
        updates["BOARD"] = profile.activeValue(FieldKey.BOARD_PLATFORM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updates["SOC_MODEL"] = profile.activeValue(FieldKey.SOC_MODEL)
        }
        profile.activeValue(FieldKey.SERIAL)?.let { updates["SERIAL"] = it }

        var count = 0
        for ((fieldName, value) in updates) {
            if (value == null) continue
            if (setStaticStringField(Build::class.java, fieldName, value)) {
                count++
            }
        }
        profile.activeValue(FieldKey.RELEASE)?.let { release ->
            if (setStaticStringField(Build.VERSION::class.java, "RELEASE", release)) {
                count++
            }
        }
        profile.activeValue(FieldKey.SECURITY_PATCH)?.let { patch ->
            if (setStaticStringField(Build.VERSION::class.java, "SECURITY_PATCH", patch)) {
                count++
            }
        }
        if (count > 0) {
            backend.log("OK", pkg, "Build.*", "Updated $count static field(s) [${backend.apiLabel}]")
        }
    }

    fun applyAll(
        pkg: String,
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend,
        applyEarlyBuild: Boolean = true
    ): ApplyResult {
        if (applyEarlyBuild) {
            applyEarlyBuildFields(pkg, profile, backend)
        }

        var ok = 0
        var fail = 0

        fun runHook(name: String, block: () -> Boolean) {
            try {
                if (block()) {
                    ok++
                }
            } catch (t: Throwable) {
                fail++
                backend.log("WARN", pkg, name, "${t.javaClass.simpleName}: ${t.message}")
            }
        }

        runHook("Build.getSerial") { hookBuildGetSerial(profile, backend) }
        runHook("SystemProperties") { hookSystemProperties(classLoader, profile, backend) }
        runHook("TelephonyManager") { hookTelephony(profile, backend) }
        runHook("SubscriptionInfo") { hookSubscriptionInfo(profile, backend) }
        runHook("EuiccManager") { hookEuicc(classLoader, profile, backend) }
        runHook("PackageManager.eSIM") { hookPackageManagerEsim(classLoader, profile, backend) }
        runHook("WifiInfo.getMacAddress") { hookWifiMac(classLoader, profile, backend) }
        runHook("NetworkInterface.MAC") { hookNetworkInterfaceMac(profile, backend) }
        runHook("Settings.Secure") { hookAndroidId(classLoader, profile, backend) }
        runHook("Settings.Global") { hookDeviceName(classLoader, profile, backend) }
        runHook("MediaDrm.ID") { hookMediaDrmId(profile, backend) }
        runHook("Locale") { hookLocale(profile, backend) }
        runHook("TimeZone") { hookTimeZone(profile, backend) }
        runHook("WebView.UserAgent") { hookUserAgent(profile, backend) }

        backend.log("INFO", pkg, "HookEngine", "Applied $ok group(s), $fail warning(s) [${backend.apiLabel}]")
        return ApplyResult(ok, fail)
    }

    private fun hookBuildGetSerial(profile: SpoofProfile, backend: HookBackend): Boolean {
        val serial = profile.activeValue(FieldKey.SERIAL) ?: return false
        val method = findMethod(Build::class.java, "getSerial") ?: return false
        return hookOnce(method, backend) { serial }
    }

    private fun hookSystemProperties(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        val propMap = buildPropertyMap(profile)
        if (propMap.isEmpty()) return false

        val sysProps = loadClass("android.os.SystemProperties", classLoader) ?: return false
        var hooked = false
        findMethod(sysProps, "get", String::class.java)?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                val key = call.args.firstOrNull() as? String
                if (key != null && propMap.containsKey(key)) propMap[key] else call.proceed()
            } || hooked
        }
        findMethod(sysProps, "get", String::class.java, String::class.java)?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                val key = call.args.firstOrNull() as? String
                if (key != null && propMap.containsKey(key)) propMap[key] else call.proceed()
            } || hooked
        }
        return hooked
    }

    private fun buildPropertyMap(profile: SpoofProfile): Map<String, String> {
        val map = mutableMapOf<String, String>()

        fun put(key: String, field: FieldKey) {
            profile.activeValue(field)?.let { map[key] = it }
        }

        fun putRaw(key: String, value: String?) {
            if (!value.isNullOrEmpty()) map[key] = value
        }

        val brand = profile.activeValue(FieldKey.BRAND)
        val manufacturer = profile.activeValue(FieldKey.MANUFACTURER)
        val model = profile.activeValue(FieldKey.MODEL)
        val device = profile.activeValue(FieldKey.DEVICE)
        val product = profile.activeValue(FieldKey.PRODUCT)
        val fingerprint = profile.activeValue(FieldKey.FINGERPRINT)
        val prefixes = listOf("", "system.", "vendor.", "odm.", "product.")

        for (p in prefixes) {
            putRaw("ro.product.${p}brand", brand)
            putRaw("ro.product.${p}manufacturer", manufacturer)
            putRaw("ro.product.${p}model", model)
            putRaw("ro.product.${p}device", device)
            putRaw("ro.product.${p}name", product)
            if (p.isEmpty()) {
                putRaw("ro.build.fingerprint", fingerprint)
            } else {
                putRaw("ro.${p}build.fingerprint", fingerprint)
            }
        }

        put("ro.product.marketname", FieldKey.DEVICE_NAME)
        put("ro.build.display", FieldKey.DISPLAY_ID)
        put("ro.build.display.id", FieldKey.DISPLAY_ID)
        put("ro.build.id", FieldKey.BUILD_ID)
        put("ro.build.version.release", FieldKey.RELEASE)
        put("ro.build.version.security_patch", FieldKey.SECURITY_PATCH)
        put("ro.board.platform", FieldKey.BOARD_PLATFORM)
        put("ro.hardware", FieldKey.HARDWARE)
        put("ro.mediatek.platform", FieldKey.MEDIATEK_PLATFORM)
        put("ro.soc.model", FieldKey.SOC_MODEL)
        put("ro.serialno", FieldKey.SERIAL)
        put("ro.boot.serialno", FieldKey.SERIAL)

        // Samsung CSC / region sales codes
        put("ro.csc.country_code", FieldKey.CSC_COUNTRY)
        put("ro.csc.countryiso_code", FieldKey.COUNTRY_ISO)
        put("ro.csc.sales_code", FieldKey.CSC_SALES_CODE)
        put("ro.boot.sales_code", FieldKey.CSC_SALES_CODE)

        return map
    }

    private fun hookTelephony(profile: SpoofProfile, backend: HookBackend): Boolean {
        val tm = TelephonyManager::class.java
        var hooked = false

        val imei = profile.activeValue(FieldKey.IMEI)
        val imsi = profile.activeValue(FieldKey.IMSI)
        val opName = profile.activeValue(FieldKey.OPERATOR_NAME)
        val mccMnc = profile.activeValue(FieldKey.OPERATOR_MCC_MNC)
        val isoLower = profile.activeValue(FieldKey.COUNTRY_ISO)?.lowercase(Locale.US)
        val phone = profile.activeValue(FieldKey.PHONE_NUMBER)

        fun hookStr(names: List<String>, value: String?) {
            if (value == null) return
            for (name in names) {
                findMethod(tm, name)?.let { hooked = hookOnce(it, backend) { value } || hooked }
                findMethod(tm, name, Int::class.javaPrimitiveType)?.let {
                    hooked = hookOnce(it, backend) { value } || hooked
                }
            }
        }

        hookStr(listOf("getImei", "getDeviceId"), imei)
        hookStr(listOf("getSubscriberId"), imsi)
        hookStr(listOf("getSimOperatorName", "getNetworkOperatorName"), opName)
        hookStr(listOf("getSimOperator", "getNetworkOperator"), mccMnc)
        hookStr(listOf("getSimCountryIso", "getNetworkCountryIso"), isoLower)
        hookStr(listOf("getLine1Number"), phone)

        return hooked
    }

    private fun hookSubscriptionInfo(profile: SpoofProfile, backend: HookBackend): Boolean {
        val sub = SubscriptionInfo::class.java
        var hooked = false

        profile.activeValue(FieldKey.OPERATOR_NAME)?.let { op ->
            findMethod(sub, "getCarrierName")?.let { hooked = hookOnce(it, backend) { op } || hooked }
            findMethod(sub, "getDisplayName")?.let { hooked = hookOnce(it, backend) { op } || hooked }
        }
        profile.activeValue(FieldKey.COUNTRY_ISO)?.lowercase(Locale.US)?.let { iso ->
            findMethod(sub, "getCountryIso")?.let { hooked = hookOnce(it, backend) { iso } || hooked }
        }
        profile.activeValue(FieldKey.PHONE_NUMBER)?.let { phone ->
            findMethod(sub, "getNumber")?.let { hooked = hookOnce(it, backend) { phone } || hooked }
        }
        profile.activeValue(FieldKey.OPERATOR_MCC_MNC)?.filter { it.isDigit() }?.let { digits ->
            val mcc = digits.take(3)
            val mnc = digits.drop(3)
            if (mcc.length == 3) {
                findMethod(sub, "getMccString")?.let { hooked = hookOnce(it, backend) { mcc } || hooked }
                mcc.toIntOrNull()?.let { mccInt ->
                    findMethod(sub, "getMcc")?.let { hooked = hookOnce(it, backend) { mccInt } || hooked }
                }
            }
            if (mnc.isNotEmpty()) {
                findMethod(sub, "getMncString")?.let { hooked = hookOnce(it, backend) { mnc } || hooked }
                mnc.toIntOrNull()?.let { mncInt ->
                    findMethod(sub, "getMnc")?.let { hooked = hookOnce(it, backend) { mncInt } || hooked }
                }
            }
        }
        return hooked
    }

    private fun hookEuicc(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val euiccClass = loadClass("android.telephony.euicc.EuiccManager", classLoader) ?: return false
        var hooked = false

        val esimFlag = profile.activeValue(FieldKey.ESIM_ENABLED)?.equals("true", ignoreCase = true)
        val eid = profile.activeValue(FieldKey.EID)

        if (esimFlag != null) {
            findMethod(euiccClass, "isEnabled")?.let {
                hooked = hookOnce(it, backend) { esimFlag } || hooked
            }
        }
        if (eid != null) {
            findMethod(euiccClass, "getEid")?.let {
                hooked = hookOnce(it, backend) { if (esimFlag == false) null else eid } || hooked
            }
        }
        return hooked
    }

    private fun hookPackageManagerEsim(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        val flagStr = profile.activeValue(FieldKey.ESIM_ENABLED) ?: return false
        val esimEnabled = flagStr.equals("true", ignoreCase = true)
        val apm = loadClass("android.app.ApplicationPackageManager", classLoader) ?: return false
        var hooked = false

        findMethod(apm, "hasSystemFeature", String::class.java)?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                val feature = call.args.firstOrNull() as? String
                if (feature != null && euiccFeatures.contains(feature)) esimEnabled else call.proceed()
            } || hooked
        }
        findMethod(apm, "hasSystemFeature", String::class.java, Int::class.javaPrimitiveType)?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                val feature = call.args.firstOrNull() as? String
                if (feature != null && euiccFeatures.contains(feature)) esimEnabled else call.proceed()
            } || hooked
        }
        return hooked
    }

    private fun hookWifiMac(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        val mac = profile.activeValue(FieldKey.WIFI_MAC) ?: return false
        val wifiInfo = loadClass("android.net.wifi.WifiInfo", classLoader) ?: return false
        val method = findMethod(wifiInfo, "getMacAddress") ?: return false
        return hookOnce(method, backend) { mac }
    }

    private fun hookNetworkInterfaceMac(profile: SpoofProfile, backend: HookBackend): Boolean {
        val mac = profile.activeValue(FieldKey.WIFI_MAC) ?: return false
        val bytes = Randomizer.macToBytes(mac) ?: return false
        val method = findMethod(NetworkInterface::class.java, "getHardwareAddress") ?: return false
        return hookOnce(method, backend) { call ->
            val iface = call.thisObject as? NetworkInterface
            val name = iface?.name?.lowercase(Locale.US).orEmpty()
            if (name.startsWith("wlan") || name.startsWith("eth")) bytes.copyOf() else call.proceed()
        }
    }

    private fun hookAndroidId(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        val androidId = profile.activeValue(FieldKey.ANDROID_ID) ?: return false
        val secure = loadClass("android.provider.Settings\$Secure", classLoader) ?: return false
        val method = findMethod(secure, "getString", ContentResolver::class.java, String::class.java) ?: return false
        return hookOnce(method, backend) { call ->
            if (call.args.getOrNull(1) == "android_id") androidId else call.proceed()
        }
    }

    private fun hookDeviceName(
        classLoader: ClassLoader,
        profile: SpoofProfile,
        backend: HookBackend
    ): Boolean {
        val deviceName = profile.activeValue(FieldKey.DEVICE_NAME) ?: return false
        val global = loadClass("android.provider.Settings\$Global", classLoader) ?: return false
        val method = findMethod(global, "getString", ContentResolver::class.java, String::class.java) ?: return false
        return hookOnce(method, backend) { call ->
            val key = call.args.getOrNull(1) as? String
            if (key == "device_name" || key == "bluetooth_name") deviceName else call.proceed()
        }
    }

    private fun hookMediaDrmId(profile: SpoofProfile, backend: HookBackend): Boolean {
        val drmHex = profile.activeValue(FieldKey.DRM_ID) ?: return false
        val bytes = Randomizer.hexToBytes(drmHex) ?: return false
        val method = findMethod(MediaDrm::class.java, "getPropertyByteArray", String::class.java) ?: return false
        var hooked = hookOnce(method, backend) { call ->
            if (call.args.firstOrNull() == MediaDrm.PROPERTY_DEVICE_UNIQUE_ID) bytes.copyOf() else call.proceed()
        }
        // Some apps/detectors read the unique ID via the String overload;
        // hook both so the real Widevine ID is never leaked.
        val stringMethod = findMethod(MediaDrm::class.java, "getPropertyString", String::class.java)
        if (stringMethod != null) {
            if (hookOnce(stringMethod, backend) { call ->
                if (call.args.firstOrNull() == MediaDrm.PROPERTY_DEVICE_UNIQUE_ID) bytes.toHex() else call.proceed()
            }) hooked = true
        }
        return hooked
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }

    private fun hookLocale(profile: SpoofProfile, backend: HookBackend): Boolean {
        val tag = profile.activeValue(FieldKey.LOCALE) ?: return false
        val target = Locale.forLanguageTag(tag)
        if (target.language.isNullOrEmpty()) return false
        var hooked = false

        try {
            Locale.setDefault(target)
        } catch (_: Throwable) {
            // Best-effort process default update
        }
        findMethod(Locale::class.java, "getDefault")?.let {
            hooked = hookOnce(it, backend) { target } || hooked
        }
        findMethod(Locale::class.java, "getDefault", Locale.Category::class.java)?.let {
            hooked = hookOnce(it, backend) { target } || hooked
        }
        return hooked
    }

    private fun hookTimeZone(profile: SpoofProfile, backend: HookBackend): Boolean {
        val tzId = profile.activeValue(FieldKey.TIMEZONE) ?: return false
        val target = TimeZone.getTimeZone(tzId)
        try {
            TimeZone.setDefault(target)
        } catch (_: Throwable) {
            // Best-effort process default update
        }
        val method = findMethod(TimeZone::class.java, "getDefault") ?: return false
        return hookOnce(method, backend) { target.clone() }
    }

    private fun hookUserAgent(profile: SpoofProfile, backend: HookBackend): Boolean {
        val ua = profile.activeValue(FieldKey.USER_AGENT) ?: return false
        var hooked = false

        findMethod(WebSettings::class.java, "getDefaultUserAgent", Context::class.java)?.let {
            hooked = hookOnce(it, backend) { ua } || hooked
        }
        findMethod(System::class.java, "getProperty", String::class.java)?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                if (call.args.firstOrNull() == "http.agent") ua else call.proceed()
            } || hooked
        }
        findMethod(WebView::class.java, "getSettings")?.let { m ->
            hooked = hookOnce(m, backend) { call ->
                val settings = call.proceed()
                if (settings != null) {
                    val cls = settings.javaClass
                    if (hookedWebSettingsClasses.add(cls.name)) {
                        try {
                            findMethod(cls, "getUserAgentString")?.let { uaMethod ->
                                hookOnce(uaMethod, backend) { ua }
                            }
                        } catch (_: Throwable) {
                            // Ignore OEM WebView restrictions
                        }
                    }
                }
                settings
            } || hooked
        }
        return hooked
    }

    private fun hookOnce(
        method: Method,
        backend: HookBackend,
        interceptor: MethodInterceptor
    ): Boolean {
        val sig = "${method.declaringClass.name}#${method.name}(${method.parameterTypes.joinToString(",") { it.name }})"
        if (!hookedSignatures.add(sig)) return false
        try {
            backend.hookMethod(method, interceptor)
        } catch (t: Throwable) {
            // Registration failed: allow a later retry of the same method
            // instead of leaving it permanently marked as hooked.
            hookedSignatures.remove(sig)
            throw t
        }
        return true
    }

    private fun setStaticStringField(clazz: Class<*>, name: String, value: String): Boolean {
        return try {
            val field: Field = clazz.getDeclaredField(name)
            field.isAccessible = true
            field.set(null, value)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun findMethod(clazz: Class<*>, name: String, vararg params: Class<*>?): Method? {
        if (params.any { it == null }) return null
        val nonNullParams = Array(params.size) { i -> params[i]!! }
        var cur: Class<*>? = clazz
        while (cur != null) {
            try {
                val m = cur.getDeclaredMethod(name, *nonNullParams)
                m.isAccessible = true
                return m
            } catch (_: NoSuchMethodException) {
                cur = cur.superclass
            }
        }
        return null
    }

    private fun loadClass(name: String, classLoader: ClassLoader?): Class<*>? {
        return try {
            Class.forName(name, false, classLoader)
        } catch (_: Throwable) {
            try {
                Class.forName(name)
            } catch (_: Throwable) {
                null
            }
        }
    }
}
