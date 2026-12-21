package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.model.CountryProfiles
import io.github.likith007.opendevicemask.model.DeviceProfiles
import io.github.likith007.opendevicemask.model.FieldKey
import io.github.likith007.opendevicemask.model.SpoofProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsistencyGuardTest {

    private val device = DeviceProfiles.default
    private val country = CountryProfiles.default

    private fun validProfile(): SpoofProfile =
        Randomizer.createProfile(id = "test", name = "Test", device = device, country = country)

    @Test
    fun freshlyRandomizedProfile_hasNoErrors() {
        val profile = validProfile()
        val issues = ConsistencyGuard.inspect(profile)
        assertTrue(
            "Expected no errors, got: ${issues.filter { it.isError }}",
            issues.none { it.isError }
        )
    }

    @Test
    fun inconsistentImei_isFlaggedAsError() {
        val profile = validProfile()
        val bad = profile.copy(values = profile.values + (FieldKey.IMEI to "12345"))
        val issues = ConsistencyGuard.inspect(bad)
        assertTrue("Bad IMEI must be flagged", issues.any { it.key == FieldKey.IMEI && it.isError })
    }

    @Test
    fun malformedMac_isFlaggedAsError() {
        val profile = validProfile()
        val bad = profile.copy(values = profile.values + (FieldKey.WIFI_MAC to "not-a-mac"))
        val issues = ConsistencyGuard.inspect(bad)
        assertTrue(issues.any { it.key == FieldKey.WIFI_MAC && it.isError })
    }

    @Test
    fun disabledFields_areNotFlagged() {
        val profile = validProfile()
        val off = profile.copy(values = profile.values + (FieldKey.IMEI to "bad"))
        val issuesOn = ConsistencyGuard.inspect(off)
        assertTrue(issuesOn.any { it.key == FieldKey.IMEI && it.isError })
        val off2 = off.copy(enabledFields = off.enabledFields - FieldKey.IMEI)
        val issues = ConsistencyGuard.inspect(off2)
        assertTrue("Disabled field must not produce errors",
            issues.none { it.key == FieldKey.IMEI && it.isError })
    }
}
