package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile

data class ConsistencyIssue(
    val key: FieldKey,
    val message: String,
    val isError: Boolean = false
)

object ConsistencyGuard {

    fun inspect(profile: SpoofProfile): List<ConsistencyIssue> {
        val issues = mutableListOf<ConsistencyIssue>()
        val device = DeviceProfiles.byId(profile.deviceId)
        val country = CountryProfiles.byIsoAndOperator(
            profile.countryIso,
            profile.valueOf(FieldKey.OPERATOR_NAME)
        )

        val fp = profile.activeValue(FieldKey.FINGERPRINT)
        val brand = profile.activeValue(FieldKey.BRAND)
        val release = profile.activeValue(FieldKey.RELEASE)
        val model = profile.activeValue(FieldKey.MODEL)
        if (fp != null) {
            if (brand != null && !fp.contains(brand, ignoreCase = true)) {
                issues.add(ConsistencyIssue(FieldKey.FINGERPRINT, "Fingerprint does not match brand ($brand)"))
            }
            if (release != null && !fp.contains(":$release/")) {
                issues.add(ConsistencyIssue(FieldKey.FINGERPRINT, "Fingerprint Android version differs from $release"))
            }
        }

        val ua = profile.activeValue(FieldKey.USER_AGENT)
        if (ua != null) {
            if (release != null && !ua.contains("Android $release;")) {
                issues.add(ConsistencyIssue(FieldKey.USER_AGENT, "User-Agent Android version differs from $release"))
            }
            if (model != null && !ua.contains(model)) {
                issues.add(ConsistencyIssue(FieldKey.USER_AGENT, "User-Agent model differs from $model"))
            }
        }

        profile.activeValue(FieldKey.SECURITY_PATCH)?.let { patch ->
            if (!Randomizer.isValidSecurityPatch(patch)) {
                issues.add(ConsistencyIssue(FieldKey.SECURITY_PATCH, "Security patch should be YYYY-MM-DD", isError = true))
            }
        }

        val csc = profile.activeValue(FieldKey.CSC_COUNTRY)
        if (csc != null && !csc.equals(country.cscCountry, ignoreCase = true)) {
            issues.add(ConsistencyIssue(FieldKey.CSC_COUNTRY, "CSC country ($csc) differs from ${country.cscCountry}"))
        }

        val sales = profile.activeValue(FieldKey.CSC_SALES_CODE)
        if (sales != null && !sales.equals(country.salesCode, ignoreCase = true)) {
            issues.add(ConsistencyIssue(FieldKey.CSC_SALES_CODE, "Sales code ($sales) differs from ${country.salesCode}"))
        }

        val tz = profile.activeValue(FieldKey.TIMEZONE)
        if (tz != null && tz != country.timezone) {
            issues.add(ConsistencyIssue(FieldKey.TIMEZONE, "Timezone ($tz) differs from ${country.timezone}"))
        }

        val locale = profile.activeValue(FieldKey.LOCALE)
        if (locale != null && !locale.equals(country.localeTag, ignoreCase = true)) {
            issues.add(ConsistencyIssue(FieldKey.LOCALE, "Locale ($locale) differs from ${country.localeTag}"))
        }

        val mccMnc = profile.activeValue(FieldKey.OPERATOR_MCC_MNC)?.filter { it.isDigit() }
        val imsi = profile.activeValue(FieldKey.IMSI)?.filter { it.isDigit() }
        if (mccMnc != null && !mccMnc.startsWith(country.mcc)) {
            issues.add(ConsistencyIssue(FieldKey.OPERATOR_MCC_MNC, "MCC ($mccMnc) does not start with ${country.mcc}"))
        }
        if (mccMnc != null && imsi != null && !imsi.startsWith(mccMnc)) {
            issues.add(ConsistencyIssue(FieldKey.IMSI, "IMSI prefix does not match MCC/MNC ($mccMnc)"))
        }

        profile.activeValue(FieldKey.IMEI)?.let { imei ->
            if (!Randomizer.isValidImei(imei)) {
                issues.add(ConsistencyIssue(FieldKey.IMEI, "IMEI failed 15-digit Luhn check", isError = true))
            }
        }
        profile.activeValue(FieldKey.EID)?.let { eid ->
            if (!Randomizer.isValidEid(eid)) {
                issues.add(ConsistencyIssue(FieldKey.EID, "EID failed 32-digit Luhn check", isError = true))
            }
        }
        profile.activeValue(FieldKey.WIFI_MAC)?.let { mac ->
            if (!Randomizer.isValidMac(mac)) {
                issues.add(ConsistencyIssue(FieldKey.WIFI_MAC, "MAC format should be XX:XX:XX:XX:XX:XX", isError = true))
            }
        }
        profile.activeValue(FieldKey.ANDROID_ID)?.let { aid ->
            if (!Randomizer.isValidAndroidId(aid)) {
                issues.add(ConsistencyIssue(FieldKey.ANDROID_ID, "Android ID should be 16 hex characters", isError = true))
            }
        }
        profile.activeValue(FieldKey.DRM_ID)?.let { drm ->
            if (!Randomizer.isValidDrmId(drm)) {
                issues.add(ConsistencyIssue(FieldKey.DRM_ID, "DRM ID should be 64 hex characters", isError = true))
            }
        }

        val esim = profile.activeValue(FieldKey.ESIM_ENABLED)
        if (esim == "true" && !device.supportsEsim) {
            issues.add(ConsistencyIssue(FieldKey.ESIM_ENABLED, "${device.label} preset does not list eSIM"))
        }

        return issues
    }

    fun scorePercent(profile: SpoofProfile): Int {
        val issues = inspect(profile)
        if (issues.isEmpty()) return 100
        val penalty = issues.sumOf { if (it.isError) 18 else 10 }
        return (100 - penalty).coerceIn(10, 95)
    }

    fun autoSync(profile: SpoofProfile): SpoofProfile {
        val device = DeviceProfiles.byId(profile.deviceId)
        val country = CountryProfiles.byIsoAndOperator(
            profile.countryIso,
            profile.valueOf(FieldKey.OPERATOR_NAME)
        )
        var synced = Randomizer.applyDevicePreset(profile, device)
        synced = Randomizer.applyCountryPreset(synced, country)

        val updated = synced.values.toMutableMap()
        if (!Randomizer.isValidImei(updated[FieldKey.IMEI].orEmpty())) {
            updated[FieldKey.IMEI] = Randomizer.randomImei(device.tacPrefix)
        }
        if (!Randomizer.isValidEid(updated[FieldKey.EID].orEmpty())) {
            updated[FieldKey.EID] = Randomizer.randomEid(device.eidPrefix)
        }
        if (!Randomizer.isValidMac(updated[FieldKey.WIFI_MAC].orEmpty())) {
            updated[FieldKey.WIFI_MAC] = Randomizer.randomMac()
        }
        if (!Randomizer.isValidAndroidId(updated[FieldKey.ANDROID_ID].orEmpty())) {
            updated[FieldKey.ANDROID_ID] = Randomizer.randomAndroidId()
        }
        if (!Randomizer.isValidDrmId(updated[FieldKey.DRM_ID].orEmpty())) {
            updated[FieldKey.DRM_ID] = Randomizer.randomDrmId()
        }
        if (!Randomizer.isValidSecurityPatch(updated[FieldKey.SECURITY_PATCH].orEmpty())) {
            updated[FieldKey.SECURITY_PATCH] = device.securityPatch
        }
        return synced.copy(values = updated)
    }
}
