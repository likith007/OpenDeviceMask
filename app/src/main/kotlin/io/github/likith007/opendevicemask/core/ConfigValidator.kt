package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.AppConfig
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile
import org.json.JSONObject

/** Validates untrusted config JSON before it can touch the stored configuration. */
object ConfigValidator {

    const val MAX_IMPORT_BYTES = 512 * 1024
    const val MAX_TARGETS = 2000
    const val MAX_CUSTOM_PROFILES = 50
    const val MAX_VALUE_LENGTH = 512

    private val PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private val IMSI_REGEX = Regex("^\\d{14,15}$")

    sealed interface ImportOutcome {
        data class Accepted(val config: AppConfig, val warnings: List<String>) : ImportOutcome
        data class Rejected(val reason: String) : ImportOutcome
    }

    fun isValidPackageName(name: String): Boolean =
        name.length <= 255 && PACKAGE_REGEX.matches(name)

    fun validate(raw: String): ImportOutcome {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) {
            return reject("File is larger than ${MAX_IMPORT_BYTES / 1024} KB")
        }
        val obj = try {
            JSONObject(raw)
        } catch (_: Throwable) {
            return reject("Not valid JSON")
        }
        val globalObj = obj.optJSONObject("globalProfile")
            ?: return reject("Missing globalProfile: not an OpenDeviceMask config")
        profileError(globalObj, "globalProfile")?.let { return reject(it) }

        val customArr = obj.optJSONArray("customProfiles")
        if (customArr != null) {
            if (customArr.length() > MAX_CUSTOM_PROFILES) {
                return reject("More than $MAX_CUSTOM_PROFILES custom profiles")
            }
            for (i in 0 until customArr.length()) {
                val po = customArr.optJSONObject(i)
                    ?: return reject("customProfiles[$i] is not an object")
                profileError(po, "customProfiles[$i]")?.let { return reject(it) }
            }
        }

        val targetsArr = obj.optJSONArray("targetPackages")
        if (targetsArr != null) {
            if (targetsArr.length() > MAX_TARGETS) return reject("More than $MAX_TARGETS target packages")
            for (i in 0 until targetsArr.length()) {
                if (targetsArr.isNull(i) || !isValidPackageName(targetsArr.optString(i).trim())) {
                    return reject("Invalid package name at targetPackages[$i]")
                }
            }
        }

        val mapObj = obj.optJSONObject("appProfileMap")
        if (mapObj != null) {
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                if (!isValidPackageName(pkg)) return reject("Invalid package name in appProfileMap")
            }
        }

        val config = try {
            AppConfig.fromJson(obj)
        } catch (t: Throwable) {
            return reject("Config could not be read: ${t.javaClass.simpleName}")
        }

        val ids = config.customProfiles.map { it.id }
        if (ids.any { it.isBlank() }) return reject("A custom profile has no id")
        if (ids.contains(SpoofProfile.GLOBAL_ID)) return reject("A custom profile uses the reserved id 'global'")
        if (ids.toSet().size != ids.size) return reject("Duplicate custom profile ids")

        val warnings = mutableListOf<String>()
        val known = ids.toSet() + SpoofProfile.GLOBAL_ID
        val cleanMap = config.appProfileMap.filter { (pkg, pid) ->
            val ok = pid in known
            if (!ok) warnings.add("Dropped mapping for $pkg: profile '$pid' does not exist")
            ok
        }
        return ImportOutcome.Accepted(config.copy(appProfileMap = cleanMap), warnings)
    }

    private fun reject(reason: String) = ImportOutcome.Rejected(reason)

    private fun profileError(po: JSONObject, label: String): String? {
        val values = po.optJSONObject("values") ?: return null
        val keys = values.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val fk = FieldKey.fromName(name) ?: continue
            if (values.isNull(name)) return "$label.values.$name is null"
            val v = values.opt(name)
            if (v !is String) return "$label.values.$name must be text"
            if (v.length > MAX_VALUE_LENGTH) return "$label.values.$name is too long"
            formatError(fk, v.trim())?.let { return "$label: $it" }
        }
        return null
    }

    private fun formatError(key: FieldKey, v: String): String? {
        if (v.isEmpty()) return null
        return when (key) {
            FieldKey.IMEI -> if (Randomizer.isValidImei(v)) null else "IMEI must be 15 digits with a valid Luhn check"
            FieldKey.EID -> if (Randomizer.isValidEid(v)) null else "EID must be 32 digits"
            FieldKey.WIFI_MAC -> if (Randomizer.isValidMac(v)) null else "Wi-Fi MAC must be XX:XX:XX:XX:XX:XX"
            FieldKey.ANDROID_ID -> if (Randomizer.isValidAndroidId(v)) null else "Android ID must be 16 hex characters"
            FieldKey.DRM_ID -> if (Randomizer.isValidDrmId(v)) null else "DRM ID must be 64 hex characters"
            FieldKey.SECURITY_PATCH -> if (Randomizer.isValidSecurityPatch(v)) null else "Security patch must be YYYY-MM-DD"
            FieldKey.IMSI -> if (IMSI_REGEX.matches(v)) null else "IMSI must be 14-15 digits"
            else -> null
        }
    }
}
