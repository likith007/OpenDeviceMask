package io.github.openmask.model

import io.github.openmask.core.Randomizer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpoofConfigTest {

    @Test
    fun profileJson_roundTrips() {
        val device = DeviceProfiles.default
        val country = CountryProfiles.default
        val original = Randomizer.createProfile(id = "rt", name = "Round Trip", device = device, country = country)
        val json = original.toJson().toString()
        val restored = SpoofProfile.fromJson(JSONObject(json))
        assertEquals(original.id, restored.id)
        assertEquals(original.deviceId, restored.deviceId)
        assertEquals(original.countryIso, restored.countryIso)
        assertEquals(original.values.size, restored.values.size)
        assertEquals(original.values[FieldKey.IMEI], restored.values[FieldKey.IMEI])
    }

    @Test
    fun fromJson_handlesMissingFieldsGracefully() {
        val profile = SpoofProfile.fromJson(JSONObject("{}"))
        assertNotNull(profile)
        assertTrue(DeviceProfiles.all.any { it.id == profile.deviceId })
    }

    @Test
    fun countryAndDeviceLookups_areConsistent() {
        assertTrue(CountryProfiles.all.isNotEmpty())
        assertTrue(DeviceProfiles.all.isNotEmpty())
        val ids = DeviceProfiles.all.map { it.id }
        assertEquals("Device ids must be unique", ids.size, ids.toSet().size)
        val isos = CountryProfiles.all.map { it.iso }
        assertEquals("Country ISOs must be unique", isos.size, isos.toSet().size)
    }

    @Test
    fun unknownIds_resolveToDefault() {
        assertEquals(DeviceProfiles.default.id, DeviceProfiles.byId("no_such_device").id)
        assertEquals(DeviceProfiles.default.id, DeviceProfiles.byId(null).id)
    }
}
