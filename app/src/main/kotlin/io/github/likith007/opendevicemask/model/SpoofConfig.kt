package io.github.likith007.opendevicemask.model

import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val id: String, val label: String, val tagline: String) {
    OBSIDIAN("obsidian", "Obsidian Mint", "Slate & emerald glow"),
    IMPERIAL_GOLD("imperial_gold", "Imperial Gold", "Onyx & brushed champagne"),
    SAPPHIRE("sapphire", "Sapphire Crown", "Midnight indigo & ice"),
    EMERALD("emerald", "Emerald Velvet", "Deep pine & warm gold"),
    AMETHYST("amethyst", "Royal Amethyst", "Plum & rose-gold sheen"),
    AURORA("aurora", "Midnight Aurora", "Deep navy & sky-violet"),
    CRIMSON("crimson", "Cyber Crimson", "Carbon & ruby-magenta"),
    ARCTIC("arctic", "Arctic Glass", "Glacial cyan & cobalt"),
    EMBER("ember", "Sunset Ember", "Warm charcoal & coral"),
    DAYLIGHT("daylight", "Frost Daylight", "Crisp pearl & mint-sky");

    companion object {
        fun fromId(id: String?): ThemeMode = when (id) {
            "amoled" -> OBSIDIAN
            "nebula" -> AMETHYST
            else -> entries.firstOrNull { it.id == id } ?: OBSIDIAN
        }
    }
}

enum class FieldGroup(val title: String, val subtitle: String) {
    DEVICE_BUILD("Device & Build", "Model, name, patch, fingerprint, SoC, hardware, serial"),
    REGION_CARRIER("Region & Carrier", "CSC, sales code, operator, MCC/MNC, timezone, phone"),
    SIM_ESIM("SIM & eSIM", "IMEI, IMSI, eSIM feature flag, EID"),
    NETWORK_BROWSER("Network & Browser", "Wi-Fi MAC, Android ID, DRM ID, WebView User-Agent")
}

enum class FieldKey(
    val group: FieldGroup,
    val label: String,
    val propertyHint: String,
    val isSensitive: Boolean = false
) {
    // Device & Build
    BRAND(FieldGroup.DEVICE_BUILD, "Brand", "ro.product.brand / Build.BRAND"),
    MANUFACTURER(FieldGroup.DEVICE_BUILD, "Manufacturer", "ro.product.manufacturer"),
    MODEL(FieldGroup.DEVICE_BUILD, "Model", "ro.product.model / Build.MODEL"),
    DEVICE_NAME(FieldGroup.DEVICE_BUILD, "Device Name", "Settings.Global.device_name"),
    DEVICE(FieldGroup.DEVICE_BUILD, "Device Code", "ro.product.device / Build.DEVICE"),
    PRODUCT(FieldGroup.DEVICE_BUILD, "Product Name", "ro.product.name / Build.PRODUCT"),
    DISPLAY_ID(FieldGroup.DEVICE_BUILD, "Display ID", "ro.build.display / Build.DISPLAY"),
    BUILD_ID(FieldGroup.DEVICE_BUILD, "Build ID", "ro.build.id / Build.ID"),
    RELEASE(FieldGroup.DEVICE_BUILD, "Android Version", "ro.build.version.release"),
    SECURITY_PATCH(FieldGroup.DEVICE_BUILD, "Security Patch", "ro.build.version.security_patch"),
    FINGERPRINT(FieldGroup.DEVICE_BUILD, "Fingerprint", "ro.build.fingerprint"),
    BOARD_PLATFORM(FieldGroup.DEVICE_BUILD, "Board Platform", "ro.board.platform"),
    HARDWARE(FieldGroup.DEVICE_BUILD, "Hardware", "ro.hardware / Build.HARDWARE"),
    MEDIATEK_PLATFORM(FieldGroup.DEVICE_BUILD, "MediaTek Platform", "ro.mediatek.platform"),
    SOC_MODEL(FieldGroup.DEVICE_BUILD, "SoC Model", "ro.soc.model / Build.SOC_MODEL"),
    SERIAL(FieldGroup.DEVICE_BUILD, "Serial Number", "ro.serialno / ro.boot.serialno", isSensitive = true),

    // Region & Carrier
    COUNTRY_ISO(FieldGroup.REGION_CARRIER, "Country ISO", "ro.csc.countryiso_code / SIM ISO"),
    CSC_COUNTRY(FieldGroup.REGION_CARRIER, "CSC Country", "ro.csc.country_code"),
    CSC_SALES_CODE(FieldGroup.REGION_CARRIER, "CSC / Sales Code", "ro.csc.sales_code / ro.boot.sales_code"),
    OPERATOR_NAME(FieldGroup.REGION_CARRIER, "Carrier Name", "TelephonyManager.getSimOperatorName"),
    OPERATOR_MCC_MNC(FieldGroup.REGION_CARRIER, "MCC / MNC", "TelephonyManager.getSimOperator"),
    TIMEZONE(FieldGroup.REGION_CARRIER, "Time Zone", "TimeZone.getDefault"),
    LOCALE(FieldGroup.REGION_CARRIER, "Locale", "Locale.getDefault"),
    PHONE_NUMBER(FieldGroup.REGION_CARRIER, "Phone Number", "TelephonyManager.getLine1Number", isSensitive = true),

    // SIM & eSIM
    IMEI(FieldGroup.SIM_ESIM, "IMEI", "getImei / getDeviceId", isSensitive = true),
    IMSI(FieldGroup.SIM_ESIM, "IMSI / Subscriber ID", "getSubscriberId", isSensitive = true),
    ESIM_ENABLED(FieldGroup.SIM_ESIM, "eSIM Supported", "EuiccManager.isEnabled / hasSystemFeature"),
    EID(FieldGroup.SIM_ESIM, "EID (eSIM)", "EuiccManager.getEid", isSensitive = true),

    // Network & Browser
    WIFI_MAC(FieldGroup.NETWORK_BROWSER, "Wi-Fi MAC", "WifiInfo / NetworkInterface MAC", isSensitive = true),
    ANDROID_ID(FieldGroup.NETWORK_BROWSER, "Android ID", "Settings.Secure.android_id", isSensitive = true),
    DRM_ID(FieldGroup.NETWORK_BROWSER, "Widevine DRM ID", "MediaDrm.deviceUniqueId", isSensitive = true),
    USER_AGENT(FieldGroup.NETWORK_BROWSER, "WebView User-Agent", "WebSettings.getUserAgentString");

    companion object {
        fun byGroup(group: FieldGroup): List<FieldKey> = entries.filter { it.group == group }
        fun fromName(name: String): FieldKey? = entries.firstOrNull { it.name == name }
    }
}

data class DeviceProfile(
    val id: String,
    val brand: String,
    val manufacturer: String,
    val model: String,
    val device: String,
    val product: String,
    val displayId: String,
    val buildId: String,
    val release: String,
    val fingerprint: String,
    val boardPlatform: String,
    val hardware: String,
    val mediatekPlatform: String,
    val socModel: String,
    val tacPrefix: String,
    val eidPrefix: String,
    val supportsEsim: Boolean,
    val chromeMajor: String,
    val displayName: String = "",
    val securityPatch: String = "2026-10-05"
) {
    val label: String get() = displayName.ifEmpty { "$brand $model" }

    val chipsetFamily: String get() = when {
        socModel.startsWith("SM", ignoreCase = true) -> "Snapdragon"
        socModel.contains("Dimensity", ignoreCase = true) -> "Dimensity"
        socModel.contains("Helio", ignoreCase = true) -> "Helio"
        socModel.contains("Tensor", ignoreCase = true) -> "Tensor"
        socModel.contains("Exynos", ignoreCase = true) -> "Exynos"
        else -> socModel
    }
}

data class CountryProfile(
    val iso: String,
    val flag: String,
    val name: String,
    val cscCountry: String,
    val salesCode: String,
    val operatorName: String,
    val mcc: String,
    val mnc: String,
    val timezone: String,
    val localeTag: String,
    val phoneFormat: String,
    val leadingDigits: String = "23456789"
) {
    val mccMnc: String get() = "$mcc$mnc"
    val label: String get() = "$flag $name ($iso)"
}

data class SpoofProfile(
    val id: String,
    val name: String,
    val deviceId: String,
    val countryIso: String,
    val values: Map<FieldKey, String>,
    val enabledFields: Set<FieldKey>,
    val pinnedFields: Set<FieldKey> = emptySet()
) {
    fun valueOf(key: FieldKey): String = values[key].orEmpty()
    fun isEnabled(key: FieldKey): Boolean = enabledFields.contains(key)
    fun isPinned(key: FieldKey): Boolean = pinnedFields.contains(key)

    fun activeValue(key: FieldKey): String? {
        if (!isEnabled(key)) return null
        val v = values[key]?.trim().orEmpty()
        return if (v.isEmpty()) null else v
    }

    fun toJson(): JSONObject {
        val valuesObj = JSONObject()
        values.forEach { (k, v) -> valuesObj.put(k.name, v) }
        val enabledArr = JSONArray()
        enabledFields.forEach { enabledArr.put(it.name) }
        val pinnedArr = JSONArray()
        pinnedFields.forEach { pinnedArr.put(it.name) }
        return JSONObject()
            .put("id", id)
            .put("name", name)
            .put("deviceId", deviceId)
            .put("countryIso", countryIso)
            .put("values", valuesObj)
            .put("enabledFields", enabledArr)
            .put("pinnedFields", pinnedArr)
    }

    companion object {
        fun fromJson(obj: JSONObject): SpoofProfile {
            val valuesMap = mutableMapOf<FieldKey, String>()
            val valuesObj = obj.optJSONObject("values")
            if (valuesObj != null) {
                val keys = valuesObj.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val fk = FieldKey.fromName(name) ?: continue
                    valuesMap[fk] = valuesObj.optString(name, "")
                }
            }
            val enabledSet = mutableSetOf<FieldKey>()
            val enabledArr = obj.optJSONArray("enabledFields")
            if (enabledArr != null) {
                for (i in 0 until enabledArr.length()) {
                    FieldKey.fromName(enabledArr.optString(i))?.let { enabledSet.add(it) }
                }
            }
            val pinnedSet = mutableSetOf<FieldKey>()
            val pinnedArr = obj.optJSONArray("pinnedFields")
            if (pinnedArr != null) {
                for (i in 0 until pinnedArr.length()) {
                    FieldKey.fromName(pinnedArr.optString(i))?.let { pinnedSet.add(it) }
                }
            }
            return SpoofProfile(
                id = obj.optString("id", GLOBAL_ID),
                name = obj.optString("name", "Global Default"),
                deviceId = obj.optString("deviceId", DeviceProfiles.default.id),
                countryIso = obj.optString("countryIso", CountryProfiles.default.iso),
                values = valuesMap,
                enabledFields = enabledSet,
                pinnedFields = pinnedSet
            )
        }

        const val GLOBAL_ID = "global"
    }
}

data class IdentitySnapshot(
    val timestamp: Long,
    val label: String,
    val profile: SpoofProfile
) {
    fun toJson(): JSONObject = JSONObject()
        .put("timestamp", timestamp)
        .put("label", label)
        .put("profile", profile.toJson())

    companion object {
        fun fromJson(obj: JSONObject): IdentitySnapshot? {
            val pObj = obj.optJSONObject("profile") ?: return null
            return IdentitySnapshot(
                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                label = obj.optString("label", "Snapshot"),
                profile = SpoofProfile.fromJson(pObj)
            )
        }
    }
}

data class AppConfig(
    val globalProfile: SpoofProfile,
    val customProfiles: List<SpoofProfile> = emptyList(),
    val targetPackages: Set<String> = emptySet(),
    val appProfileMap: Map<String, String> = emptyMap(),
    val themeMode: ThemeMode = ThemeMode.IMPERIAL_GOLD,
    val pureOledBlack: Boolean = false,
    val useDynamicColors: Boolean = false,
    val privacyMask: Boolean = true,
    val secureScreen: Boolean = false,
    val compactMode: Boolean = false,
    val rootForceStopEnabled: Boolean = false,
    val floatingEnabled: Boolean = false,
    val setupDismissed: Boolean = false,
    val favoriteDeviceIds: Set<String> = DEFAULT_FAVORITES,
    val recentDeviceIds: List<String> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun allProfiles(): List<SpoofProfile> = listOf(globalProfile) + customProfiles

    fun profileById(id: String?): SpoofProfile {
        if (id == null || id == SpoofProfile.GLOBAL_ID) return globalProfile
        return customProfiles.firstOrNull { it.id == id } ?: globalProfile
    }

    fun resolveProfileForPackage(packageName: String): SpoofProfile? {
        if (!targetPackages.contains(packageName)) return null
        return profileById(appProfileMap[packageName])
    }

    fun toJson(): JSONObject {
        val customArr = JSONArray()
        customProfiles.forEach { customArr.put(it.toJson()) }
        val targetsArr = JSONArray()
        targetPackages.sorted().forEach { targetsArr.put(it) }
        val mapObj = JSONObject()
        appProfileMap.forEach { (pkg, pid) -> mapObj.put(pkg, pid) }
        val favArr = JSONArray()
        favoriteDeviceIds.sorted().forEach { favArr.put(it) }
        val recArr = JSONArray()
        recentDeviceIds.take(8).forEach { recArr.put(it) }
        return JSONObject()
            .put("version", SCHEMA_VERSION)
            .put("globalProfile", globalProfile.toJson())
            .put("customProfiles", customArr)
            .put("targetPackages", targetsArr)
            .put("appProfileMap", mapObj)
            .put("themeMode", themeMode.id)
            .put("pureOledBlack", pureOledBlack)
            .put("useDynamicColors", useDynamicColors)
            .put("privacyMask", privacyMask)
            .put("secureScreen", secureScreen)
            .put("compactMode", compactMode)
            .put("rootForceStopEnabled", rootForceStopEnabled)
            .put("floatingEnabled", floatingEnabled)
            .put("setupDismissed", setupDismissed)
            .put("favoriteDeviceIds", favArr)
            .put("recentDeviceIds", recArr)
            .put("updatedAt", updatedAt)
    }

    companion object {
        const val SCHEMA_VERSION = 3
        val DEFAULT_FAVORITES = setOf(
            "poco_f7_ultra",
            "poco_x7_pro",
            "poco_f7",
            "pixel_10_pro_xl",
            "s26_ultra",
            "oneplus_15"
        )

        fun fromJson(obj: JSONObject): AppConfig {
            val globalObj = obj.optJSONObject("globalProfile")
            val globalProfile = if (globalObj != null) {
                SpoofProfile.fromJson(globalObj)
            } else {
                defaultConfig().globalProfile
            }
            val customList = mutableListOf<SpoofProfile>()
            val customArr = obj.optJSONArray("customProfiles")
            if (customArr != null) {
                for (i in 0 until customArr.length()) {
                    customArr.optJSONObject(i)?.let { customList.add(SpoofProfile.fromJson(it)) }
                }
            }
            val targets = mutableSetOf<String>()
            val targetsArr = obj.optJSONArray("targetPackages")
            if (targetsArr != null) {
                for (i in 0 until targetsArr.length()) {
                    val pkg = targetsArr.optString(i).trim()
                    if (pkg.isNotEmpty()) targets.add(pkg)
                }
            }
            val map = mutableMapOf<String, String>()
            val mapObj = obj.optJSONObject("appProfileMap")
            if (mapObj != null) {
                val keys = mapObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val pid = mapObj.optString(pkg).trim()
                    if (pkg.isNotEmpty() && pid.isNotEmpty()) map[pkg] = pid
                }
            }
            val favs = mutableSetOf<String>()
            val favArr = obj.optJSONArray("favoriteDeviceIds")
            if (favArr != null) {
                for (i in 0 until favArr.length()) {
                    val id = favArr.optString(i).trim()
                    if (id.isNotEmpty()) favs.add(id)
                }
            }
            val recents = mutableListOf<String>()
            val recArr = obj.optJSONArray("recentDeviceIds")
            if (recArr != null) {
                for (i in 0 until recArr.length()) {
                    val id = recArr.optString(i).trim()
                    if (id.isNotEmpty() && !recents.contains(id)) recents.add(id)
                }
            }
            val rawTheme = obj.optString("themeMode")
            val legacyAmoled = rawTheme == "amoled"
            return AppConfig(
                globalProfile = globalProfile,
                customProfiles = customList,
                targetPackages = targets,
                appProfileMap = map,
                themeMode = ThemeMode.fromId(rawTheme),
                pureOledBlack = obj.optBoolean("pureOledBlack", legacyAmoled),
                useDynamicColors = obj.optBoolean("useDynamicColors", false),
                privacyMask = obj.optBoolean("privacyMask", true),
                secureScreen = obj.optBoolean("secureScreen", false),
                compactMode = obj.optBoolean("compactMode", false),
                rootForceStopEnabled = obj.optBoolean("rootForceStopEnabled", false),
                floatingEnabled = obj.optBoolean("floatingEnabled", false),
                setupDismissed = obj.optBoolean("setupDismissed", false),
                favoriteDeviceIds = if (favArr != null) favs else DEFAULT_FAVORITES,
                recentDeviceIds = recents,
                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
            )
        }

        fun defaultConfig(): AppConfig {
            val dev = DeviceProfiles.default
            val ctry = CountryProfiles.default
            val base = io.github.likith007.opendevicemask.core.Randomizer.createProfile(
                id = SpoofProfile.GLOBAL_ID,
                name = "Global Default",
                device = dev,
                country = ctry
            )
            return AppConfig(globalProfile = base)
        }
    }
}
