package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.CountryProfile
import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfile
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile
import java.security.SecureRandom
import java.util.Locale

object Randomizer {

    private val rng = SecureRandom()
    private const val SERIAL_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ0123456789"
    private const val HEX_CHARS = "0123456789abcdef"
    private val MAC_SECOND_NIBBLE = charArrayOf('2', '6', 'A', 'E')
    private const val MAC_HEX = "0123456789ABCDEF"

    fun createProfile(
        id: String,
        name: String,
        device: DeviceProfile = DeviceProfiles.default,
        country: CountryProfile = CountryProfiles.default
    ): SpoofProfile {
        val values = mutableMapOf<FieldKey, String>()
        fillDeviceFields(values, device)
        fillCountryFields(values, country)
        values[FieldKey.SERIAL] = randomSerial()
        values[FieldKey.IMEI] = randomImei(device.tacPrefix)
        values[FieldKey.IMSI] = randomImsi(country.mccMnc)
        values[FieldKey.EID] = randomEid(device.eidPrefix)
        values[FieldKey.WIFI_MAC] = randomMac()
        values[FieldKey.ANDROID_ID] = randomAndroidId()
        values[FieldKey.DRM_ID] = randomDrmId()
        values[FieldKey.PHONE_NUMBER] = randomPhone(country)
        values[FieldKey.USER_AGENT] = buildUserAgent(device)

        val defaultEnabled = FieldKey.entries
            .filterNot { it == FieldKey.MEDIATEK_PLATFORM && device.mediatekPlatform.isEmpty() }
            .toSet()

        return SpoofProfile(
            id = id,
            name = name,
            deviceId = device.id,
            countryIso = country.iso,
            values = values,
            enabledFields = defaultEnabled,
            pinnedFields = emptySet()
        )
    }

    fun applyDevicePreset(profile: SpoofProfile, device: DeviceProfile): SpoofProfile {
        val updated = profile.values.toMutableMap()
        val enabled = profile.enabledFields.toMutableSet()
        val pinned = profile.pinnedFields

        val deviceFields = mapOf(
            FieldKey.BRAND to device.brand,
            FieldKey.MANUFACTURER to device.manufacturer,
            FieldKey.MODEL to device.model,
            FieldKey.DEVICE_NAME to device.label,
            FieldKey.DEVICE to device.device,
            FieldKey.PRODUCT to device.product,
            FieldKey.DISPLAY_ID to device.displayId,
            FieldKey.BUILD_ID to device.buildId,
            FieldKey.RELEASE to device.release,
            FieldKey.SECURITY_PATCH to device.securityPatch,
            FieldKey.FINGERPRINT to device.fingerprint,
            FieldKey.BOARD_PLATFORM to device.boardPlatform,
            FieldKey.HARDWARE to device.hardware,
            FieldKey.MEDIATEK_PLATFORM to device.mediatekPlatform,
            FieldKey.SOC_MODEL to device.socModel,
            FieldKey.ESIM_ENABLED to device.supportsEsim.toString(),
            FieldKey.USER_AGENT to buildUserAgent(device)
        )
        deviceFields.forEach { (key, value) ->
            if (!pinned.contains(key)) updated[key] = value
        }
        if (!pinned.contains(FieldKey.IMEI)) updated[FieldKey.IMEI] = randomImei(device.tacPrefix)
        if (!pinned.contains(FieldKey.EID)) updated[FieldKey.EID] = randomEid(device.eidPrefix)
        if (updated[FieldKey.DRM_ID].isNullOrBlank()) updated[FieldKey.DRM_ID] = randomDrmId()

        if (device.mediatekPlatform.isEmpty()) {
            enabled.remove(FieldKey.MEDIATEK_PLATFORM)
        } else {
            enabled.add(FieldKey.MEDIATEK_PLATFORM)
        }

        return profile.copy(
            deviceId = device.id,
            values = updated,
            enabledFields = enabled
        )
    }

    fun applyCountryPreset(profile: SpoofProfile, country: CountryProfile): SpoofProfile {
        val updated = profile.values.toMutableMap()
        val pinned = profile.pinnedFields
        val countryFields = mapOf(
            FieldKey.COUNTRY_ISO to country.iso,
            FieldKey.CSC_COUNTRY to country.cscCountry,
            FieldKey.CSC_SALES_CODE to country.salesCode,
            FieldKey.OPERATOR_NAME to country.operatorName,
            FieldKey.OPERATOR_MCC_MNC to country.mccMnc,
            FieldKey.TIMEZONE to country.timezone,
            FieldKey.LOCALE to country.localeTag
        )
        countryFields.forEach { (key, value) ->
            if (!pinned.contains(key)) updated[key] = value
        }
        if (!pinned.contains(FieldKey.IMSI)) updated[FieldKey.IMSI] = randomImsi(country.mccMnc)
        if (!pinned.contains(FieldKey.PHONE_NUMBER)) updated[FieldKey.PHONE_NUMBER] = randomPhone(country)

        return profile.copy(
            countryIso = country.iso,
            values = updated
        )
    }

    fun randomizeAllUnpinned(profile: SpoofProfile): SpoofProfile {
        val device = DeviceProfiles.byId(profile.deviceId)
        val country = CountryProfiles.byIsoAndOperator(
            profile.countryIso,
            profile.valueOf(FieldKey.OPERATOR_NAME)
        )
        val updated = profile.values.toMutableMap()
        val targets = listOf(
            FieldKey.SERIAL,
            FieldKey.IMEI,
            FieldKey.IMSI,
            FieldKey.EID,
            FieldKey.WIFI_MAC,
            FieldKey.ANDROID_ID,
            FieldKey.DRM_ID,
            FieldKey.PHONE_NUMBER
        )
        for (key in targets) {
            if (!profile.isPinned(key)) {
                updated[key] = randomizeField(key, device, country)
            }
        }
        return profile.copy(values = updated)
    }

    fun randomizeField(
        key: FieldKey,
        device: DeviceProfile,
        country: CountryProfile
    ): String = when (key) {
        FieldKey.SERIAL -> randomSerial()
        FieldKey.IMEI -> randomImei(device.tacPrefix)
        FieldKey.IMSI -> randomImsi(country.mccMnc)
        FieldKey.EID -> randomEid(device.eidPrefix)
        FieldKey.WIFI_MAC -> randomMac()
        FieldKey.ANDROID_ID -> randomAndroidId()
        FieldKey.DRM_ID -> randomDrmId()
        FieldKey.PHONE_NUMBER -> randomPhone(country)
        FieldKey.USER_AGENT -> buildUserAgent(device)
        FieldKey.BRAND -> device.brand
        FieldKey.MANUFACTURER -> device.manufacturer
        FieldKey.MODEL -> device.model
        FieldKey.DEVICE_NAME -> device.label
        FieldKey.DEVICE -> device.device
        FieldKey.PRODUCT -> device.product
        FieldKey.DISPLAY_ID -> device.displayId
        FieldKey.BUILD_ID -> device.buildId
        FieldKey.RELEASE -> device.release
        FieldKey.SECURITY_PATCH -> device.securityPatch
        FieldKey.FINGERPRINT -> device.fingerprint
        FieldKey.BOARD_PLATFORM -> device.boardPlatform
        FieldKey.HARDWARE -> device.hardware
        FieldKey.MEDIATEK_PLATFORM -> device.mediatekPlatform
        FieldKey.SOC_MODEL -> device.socModel
        FieldKey.COUNTRY_ISO -> country.iso
        FieldKey.CSC_COUNTRY -> country.cscCountry
        FieldKey.CSC_SALES_CODE -> country.salesCode
        FieldKey.OPERATOR_NAME -> country.operatorName
        FieldKey.OPERATOR_MCC_MNC -> country.mccMnc
        FieldKey.TIMEZONE -> country.timezone
        FieldKey.LOCALE -> country.localeTag
        FieldKey.ESIM_ENABLED -> device.supportsEsim.toString()
    }

    fun randomImei(tacPrefix: String): String {
        val clean = tacPrefix.filter { it.isDigit() }.take(8)
        val sb = StringBuilder(clean)
        while (sb.length < 14) {
            sb.append(rng.nextInt(10))
        }
        sb.append(luhnCheckDigit(sb.toString()))
        return sb.toString()
    }

    fun randomEid(eidPrefix: String): String {
        val clean = eidPrefix.filter { it.isDigit() }.take(31)
        val sb = StringBuilder(clean)
        while (sb.length < 31) {
            sb.append(rng.nextInt(10))
        }
        sb.append(luhnCheckDigit(sb.toString()))
        return sb.toString()
    }

    fun randomImsi(mccMnc: String): String {
        val clean = mccMnc.filter { it.isDigit() }.take(6)
        val sb = StringBuilder(clean)
        while (sb.length < 15) {
            sb.append(rng.nextInt(10))
        }
        return sb.toString()
    }

    fun randomMac(): String {
        val sb = StringBuilder(17)
        sb.append(MAC_HEX[rng.nextInt(MAC_HEX.length)])
        sb.append(MAC_SECOND_NIBBLE[rng.nextInt(MAC_SECOND_NIBBLE.size)])
        for (octet in 1..5) {
            sb.append(':')
            sb.append(MAC_HEX[rng.nextInt(MAC_HEX.length)])
            sb.append(MAC_HEX[rng.nextInt(MAC_HEX.length)])
        }
        return sb.toString()
    }

    fun randomSerial(length: Int = 11): String {
        val sb = StringBuilder(length)
        repeat(length) { sb.append(SERIAL_CHARS[rng.nextInt(SERIAL_CHARS.length)]) }
        return sb.toString()
    }

    fun randomAndroidId(): String {
        val sb = StringBuilder(16)
        repeat(16) { sb.append(HEX_CHARS[rng.nextInt(HEX_CHARS.length)]) }
        return sb.toString()
    }

    fun randomDrmId(): String {
        val sb = StringBuilder(64)
        repeat(64) { sb.append(HEX_CHARS[rng.nextInt(HEX_CHARS.length)]) }
        return sb.toString()
    }

    fun randomPhone(country: CountryProfile): String {
        val sb = StringBuilder(country.phoneFormat.length)
        var firstDigitUsed = false
        for (ch in country.phoneFormat) {
            if (ch == '#') {
                if (!firstDigitUsed && country.leadingDigits.isNotEmpty()) {
                    sb.append(country.leadingDigits[rng.nextInt(country.leadingDigits.length)])
                    firstDigitUsed = true
                } else {
                    sb.append(rng.nextInt(10))
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun buildUserAgent(device: DeviceProfile): String =
        "Mozilla/5.0 (Linux; Android ${device.release}; ${device.model} Build/${device.buildId}; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            // Real WebView UAs carry a 4-part Chrome version with a nonzero
            // build number; "X.0.0.0" is itself a detection fingerprint.
            "Chrome/${device.chromeMajor}.${5000 + rng.nextInt(2000)}.${150 + rng.nextInt(250)}.${10 + rng.nextInt(190)} Mobile Safari/537.36"

    fun isLuhnValid(digits: String): Boolean {
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return false
        var sum = 0
        var doubleDigit = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (doubleDigit) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }

    fun isValidImei(value: String): Boolean = value.length == 15 && isLuhnValid(value)

    fun isValidEid(value: String): Boolean = value.length == 32 && isLuhnValid(value)

    fun isValidMac(value: String): Boolean =
        Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(value.trim())

    fun isValidAndroidId(value: String): Boolean =
        Regex("^[0-9A-Fa-f]{16}$").matches(value.trim())

    fun isValidDrmId(value: String): Boolean =
        Regex("^[0-9A-Fa-f]{64}$").matches(value.trim())

    fun isValidSecurityPatch(value: String): Boolean =
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value.trim())

    fun hexToBytes(hex: String): ByteArray? {
        val clean = hex.trim()
        if (clean.length % 2 != 0 || !clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return try {
            ByteArray(clean.length / 2) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun macToBytes(mac: String): ByteArray? {
        val parts = mac.trim().split(":")
        if (parts.size != 6 || !isValidMac(mac)) return null
        return try {
            ByteArray(6) { i -> parts[i].toInt(16).toByte() }
        } catch (_: Throwable) {
            null
        }
    }

    fun maskValue(value: String, key: FieldKey): String {
        if (!key.isSensitive || value.length <= 6) return value
        return when (key) {
            FieldKey.WIFI_MAC -> value.take(5) + ":••:••:" + value.takeLast(2)
            FieldKey.PHONE_NUMBER -> value.take(5) + " •••• " + value.takeLast(2)
            else -> value.take(4) + "•".repeat((value.length - 8).coerceIn(4, 10)) + value.takeLast(4)
        }.uppercase(Locale.US).let {
            if (key == FieldKey.ANDROID_ID || key == FieldKey.DRM_ID) it.lowercase(Locale.US) else it
        }
    }

    private fun luhnCheckDigit(partial: String): Int {
        var sum = 0
        var doubleDigit = true
        for (i in partial.length - 1 downTo 0) {
            var d = partial[i] - '0'
            if (doubleDigit) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleDigit = !doubleDigit
        }
        return (10 - (sum % 10)) % 10
    }

    private fun fillDeviceFields(values: MutableMap<FieldKey, String>, device: DeviceProfile) {
        values[FieldKey.BRAND] = device.brand
        values[FieldKey.MANUFACTURER] = device.manufacturer
        values[FieldKey.MODEL] = device.model
        values[FieldKey.DEVICE_NAME] = device.label
        values[FieldKey.DEVICE] = device.device
        values[FieldKey.PRODUCT] = device.product
        values[FieldKey.DISPLAY_ID] = device.displayId
        values[FieldKey.BUILD_ID] = device.buildId
        values[FieldKey.RELEASE] = device.release
        values[FieldKey.SECURITY_PATCH] = device.securityPatch
        values[FieldKey.FINGERPRINT] = device.fingerprint
        values[FieldKey.BOARD_PLATFORM] = device.boardPlatform
        values[FieldKey.HARDWARE] = device.hardware
        values[FieldKey.MEDIATEK_PLATFORM] = device.mediatekPlatform
        values[FieldKey.SOC_MODEL] = device.socModel
        values[FieldKey.ESIM_ENABLED] = device.supportsEsim.toString()
    }

    private fun fillCountryFields(values: MutableMap<FieldKey, String>, country: CountryProfile) {
        values[FieldKey.COUNTRY_ISO] = country.iso
        values[FieldKey.CSC_COUNTRY] = country.cscCountry
        values[FieldKey.CSC_SALES_CODE] = country.salesCode
        values[FieldKey.OPERATOR_NAME] = country.operatorName
        values[FieldKey.OPERATOR_MCC_MNC] = country.mccMnc
        values[FieldKey.TIMEZONE] = country.timezone
        values[FieldKey.LOCALE] = country.localeTag
    }
}
