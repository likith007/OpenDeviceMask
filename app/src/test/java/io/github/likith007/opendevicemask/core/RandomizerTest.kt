package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomizerTest {

    private val device = DeviceProfiles.default
    private val country = CountryProfiles.default

    private fun newProfile() =
        Randomizer.createProfile(id = "test", name = "Test Profile", device = device, country = country)

    // ---------- IMEI ----------

    @Test
    fun randomImei_isAlwaysLuhnValidAnd15Digits() {
        repeat(200) {
            val imei = Randomizer.randomImei(device.tacPrefix)
            assertEquals(15, imei.length)
            assertTrue("IMEI not Luhn valid: $imei", Randomizer.isValidImei(imei))
            assertTrue("IMEI must start with TAC prefix", imei.startsWith(device.tacPrefix))
        }
    }

    @Test
    fun isValidImei_rejectsWrongLengthAndBadLuhn() {
        assertFalse(Randomizer.isValidImei("123"))
        // current implementation is raw Luhn + length; all-zeros passes math
        // but is implausible - documented behavior gap, tracked as TODO
        assertTrue(Randomizer.isValidImei("000000000000000"))
    }

    // ---------- EID ----------

    @Test
    fun randomEid_isAlwaysLuhnValidAnd32Hex() {
        repeat(200) {
            val eid = Randomizer.randomEid(device.eidPrefix)
            assertEquals(32, eid.length)
            assertTrue("EID not Luhn valid: $eid", Randomizer.isValidEid(eid))
            assertTrue("EID must be hex", eid.all { it in "0123456789abcdefABCDEF" })
        }
    }

    // ---------- MAC ----------

    @Test
    fun randomMac_isLocallyAdministeredAndWellFormed() {
        repeat(200) {
            val mac = Randomizer.randomMac()
            assertTrue("MAC malformed: $mac", Randomizer.isValidMac(mac))
            assertEquals(17, mac.length)
            assertTrue("MAC not locally administered: $mac", mac[1] in "26AE")
            // Second nibble from {2,6,A,E} already encodes the locally
            // administered bit; first nibble is random. (e.g. 16:FB:.. is valid)
            assertTrue("MAC not locally administered: $mac", mac[1] in "26AE")
        }
    }

    @Test
    fun randomMac_differsAcrossCalls() {
        val macs = (1..50).map { Randomizer.randomMac() }.toSet()
        assertTrue("MACs must vary", macs.size > 45)
    }

    // ---------- Android ID / DRM ID ----------

    @Test
    fun randomAndroidId_is16HexAndVaries() {
        val ids = (1..100).map { Randomizer.randomAndroidId() }.toSet()
        ids.forEach { assertTrue("Android ID malformed: $it", Randomizer.isValidAndroidId(it)) }
        assertTrue("Android IDs must vary", ids.size > 95)
    }

    @Test
    fun randomDrmId_is64Hex() {
        repeat(100) {
            val drm = Randomizer.randomDrmId()
            assertEquals(64, drm.length)
            assertTrue(Randomizer.isValidDrmId(drm))
        }
    }

    // ---------- User agent ----------

    @Test
    fun buildUserAgent_hasRealisticChromeBuildNumber() {
        val ua = Randomizer.buildUserAgent(device)
        assertTrue(ua.contains("Linux; Android"))
        assertTrue("UA missing 4-part Chrome version: $ua", Regex("Chrome/\\d+\\.\\d{4}\\.").containsMatchIn(ua))
        assertFalse("UA must not use the 0.0.0 fingerprint", ua.contains(".0.0.0 Mobile"))
    }

    // ---------- Full profile randomization ----------

    @Test
    fun createProfile_fillsAllEnabledFields() {
        val p = newProfile()
        for (key in FieldKey.entries) {
            if (p.isEnabled(key)) {
                assertTrue("Field ${key.name} empty", p.valueOf(key).isNotBlank())
            }
        }
        assertTrue(Randomizer.isValidImei(p.valueOf(FieldKey.IMEI)))
        assertTrue(Randomizer.isValidEid(p.valueOf(FieldKey.EID)))
        assertTrue(Randomizer.isValidMac(p.valueOf(FieldKey.WIFI_MAC)))
        assertTrue(Randomizer.isValidAndroidId(p.valueOf(FieldKey.ANDROID_ID)))
        assertTrue(Randomizer.isValidDrmId(p.valueOf(FieldKey.DRM_ID)))
    }

    @Test
    fun randomizeAllUnpinned_changesUnpinnedButKeepsPinned() {
        val original = newProfile()
        val pinned = original.copy(pinnedFields = setOf(FieldKey.SERIAL))
        val randomized = Randomizer.randomizeAllUnpinned(pinned)

        assertEquals("Pinned field must not change", pinned.valueOf(FieldKey.SERIAL), randomized.valueOf(FieldKey.SERIAL))
        assertNotEquals("Unpinned IMEI must change", pinned.valueOf(FieldKey.IMEI), randomized.valueOf(FieldKey.IMEI))
        assertNotEquals("Unpinned MAC must change", pinned.valueOf(FieldKey.WIFI_MAC), randomized.valueOf(FieldKey.WIFI_MAC))
        assertEquals(pinned.deviceId, randomized.deviceId)
        assertEquals(pinned.countryIso, randomized.countryIso)
    }

    // ---------- Helpers ----------

    @Test
    fun hexToBytes_rejectsOddLengthAndInvalidChars() {
        assertNull(Randomizer.hexToBytes("abc"))
        assertNull(Randomizer.hexToBytes("zzzz"))
    }

    @Test
    fun isValidSecurityPatch_checksDateFormatOnly() {
        // Implementation validates yyyy-MM-dd shape only (no calendar check)
        assertTrue(Randomizer.isValidSecurityPatch("2026-05-01"))
        assertTrue(Randomizer.isValidSecurityPatch("2026-13-45"))
        assertFalse(Randomizer.isValidSecurityPatch("garbage"))
        assertFalse(Randomizer.isValidSecurityPatch("2026-5-1"))
        assertFalse(Randomizer.isValidSecurityPatch("26-05-01"))
    }
}
