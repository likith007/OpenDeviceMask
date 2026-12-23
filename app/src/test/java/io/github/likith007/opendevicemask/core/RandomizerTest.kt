package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.CountryProfile
import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomizerTest {

    @Test
    fun luhnAcceptsKnownValidNumbers() {
        assertTrue(Randomizer.isLuhnValid("79927398713"))
        assertTrue(Randomizer.isValidImei("490154203237518"))
    }

    @Test
    fun luhnRejectsBadInput() {
        assertFalse(Randomizer.isLuhnValid("79927398710"))
        assertFalse(Randomizer.isLuhnValid(""))
        assertFalse(Randomizer.isLuhnValid("1234a"))
        assertFalse(Randomizer.isValidImei("49015420323751"))
        assertFalse(Randomizer.isValidImei("490154203237519"))
    }

    @Test
    fun randomImeiKeepsTacAndPassesLuhn() {
        repeat(200) {
            val imei = Randomizer.randomImei("49015420")
            assertEquals(15, imei.length)
            assertTrue(imei.startsWith("49015420"))
            assertTrue(Randomizer.isValidImei(imei))
        }
    }

    @Test
    fun randomImeiIgnoresNonDigitTacCharacters() {
        val imei = Randomizer.randomImei("49-01 54xx")
        assertTrue(imei.startsWith("490154"))
        assertTrue(Randomizer.isValidImei(imei))
    }

    @Test
    fun randomMacIsValidLocallyAdministeredUnicast() {
        repeat(500) {
            val mac = Randomizer.randomMac()
            assertEquals(17, mac.length)
            assertTrue(Randomizer.isValidMac(mac))
            val first = Randomizer.macToBytes(mac)!![0].toInt() and 0xFF
            assertEquals("multicast bit must be clear", 0, first and 1)
            assertEquals("locally-administered bit must be set", 2, first and 2)
        }
    }

    @Test
    fun randomImsiIs15DigitsWithMccMncPrefix() {
        repeat(100) {
            val imsi = Randomizer.randomImsi("40445")
            assertEquals(15, imsi.length)
            assertTrue(imsi.all { it.isDigit() })
            assertTrue(imsi.startsWith("40445"))
        }
    }

    @Test
    fun androidIdAndDrmIdHaveRequiredFormat() {
        repeat(100) {
            assertTrue(Regex("^[0-9a-f]{16}$").matches(Randomizer.randomAndroidId()))
            assertTrue(Regex("^[0-9a-f]{64}$").matches(Randomizer.randomDrmId()))
        }
        assertTrue(Randomizer.isValidAndroidId("0123456789abcdef"))
        assertFalse(Randomizer.isValidAndroidId("0123456789abcde"))
        assertFalse(Randomizer.isValidAndroidId("0123456789abcdeg"))
        assertFalse(Randomizer.isValidDrmId("abcd"))
    }

    @Test
    fun serialUsesAllowedCharactersAndRequestedLength() {
        val allowed = "ABCDEFGHJKLMNPQRSTUVWXYZ0123456789"
        repeat(100) { assertTrue(Randomizer.randomSerial().all { it in allowed }) }
        assertEquals(11, Randomizer.randomSerial().length)
        assertEquals(5, Randomizer.randomSerial(5).length)
    }

    @Test
    fun generatedValuesAreNotRepeated() {
        assertEquals(50, (1..50).map { Randomizer.randomAndroidId() }.toSet().size)
        assertEquals(50, (1..50).map { Randomizer.randomDrmId() }.toSet().size)
    }

    @Test
    fun eidHas32DigitsAndKeepsPrefix() {
        val eid = Randomizer.randomEid("89049032")
        assertEquals(32, eid.length)
        assertTrue(eid.all { it.isDigit() })
        assertTrue(eid.startsWith("89049032"))
    }

    @Test
    fun phoneFollowsFormatAndLeadingDigits() {
        val country = CountryProfile(
            iso = "XX", flag = "", name = "Testland", cscCountry = "XX", salesCode = "XXX",
            operatorName = "TestNet", mcc = "999", mnc = "01", timezone = "UTC",
            localeTag = "en-XX", phoneFormat = "+99 ##### #####", leadingDigits = "6789"
        )
        repeat(200) {
            val phone = Randomizer.randomPhone(country)
            assertEquals(country.phoneFormat.length, phone.length)
            assertTrue(phone.startsWith("+99 "))
            assertEquals(' ', phone[9])
            assertTrue(phone[4] in "6789")
        }
    }

    @Test
    fun hexToBytesParsesAndRejectsGarbage() {
        assertArrayEquals(byteArrayOf(10, -1), Randomizer.hexToBytes("0aFF"))
        assertNull(Randomizer.hexToBytes("abc"))
        assertNull(Randomizer.hexToBytes("zz"))
        assertNull(Randomizer.hexToBytes("+f"))
        assertNull(Randomizer.hexToBytes("-1"))
    }

    @Test
    fun macToBytesParsesAndRejectsGarbage() {
        assertArrayEquals(
            byteArrayOf(0x02, 0x1A, -1, 0x00, 0x10, 0x7e),
            Randomizer.macToBytes("02:1A:FF:00:10:7e")
        )
        assertNull(Randomizer.macToBytes("02:1A"))
        assertNull(Randomizer.macToBytes("-1:00:00:00:00:00"))
        assertNull(Randomizer.macToBytes("02:1A:FF:00:10:7g"))
    }

    @Test
    fun maskHidesMiddleOfSensitiveValuesOnly() {
        val masked = Randomizer.maskValue("490154203237518", FieldKey.IMEI)
        assertTrue(masked.startsWith("4901"))
        assertTrue(masked.endsWith("7518"))
        assertTrue(masked.contains("•"))
        assertFalse(masked.contains("20323"))
        assertEquals("Samsung", Randomizer.maskValue("Samsung", FieldKey.BRAND))
        assertEquals("12345", Randomizer.maskValue("12345", FieldKey.IMEI))
    }

    @Test
    fun createdProfileHasValidIdentifiers() {
        val p = Randomizer.createProfile("t", "Test")
        assertTrue(Randomizer.isValidImei(p.valueOf(FieldKey.IMEI)))
        assertTrue(Randomizer.isValidMac(p.valueOf(FieldKey.WIFI_MAC)))
        assertTrue(Randomizer.isValidAndroidId(p.valueOf(FieldKey.ANDROID_ID)))
        assertTrue(Randomizer.isValidDrmId(p.valueOf(FieldKey.DRM_ID)))
        assertEquals(32, p.valueOf(FieldKey.EID).length)
    }

    @Test
    fun randomizeAllUnpinnedKeepsPinnedFieldsAndChangesOthers() {
        val base = Randomizer.createProfile("t", "Test")
        val pinned = base.copy(pinnedFields = setOf(FieldKey.IMEI))
        val out = Randomizer.randomizeAllUnpinned(pinned)
        assertEquals(pinned.valueOf(FieldKey.IMEI), out.valueOf(FieldKey.IMEI))
        assertNotEquals(pinned.valueOf(FieldKey.ANDROID_ID), out.valueOf(FieldKey.ANDROID_ID))
        assertNotNull(out.valueOf(FieldKey.WIFI_MAC))
        assertTrue(Randomizer.isValidMac(out.valueOf(FieldKey.WIFI_MAC)))
    }
}
