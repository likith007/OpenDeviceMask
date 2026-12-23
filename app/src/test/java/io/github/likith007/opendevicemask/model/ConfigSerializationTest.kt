package io.github.likith007.opendevicemask.model

import io.github.likith007.opendevicemask.core.Randomizer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigSerializationTest {

    private fun roundTrip(cfg: AppConfig): AppConfig =
        AppConfig.fromJson(JSONObject(cfg.toJson().toString()))

    @Test
    fun roundTripPreservesScopeMappingsAndProfiles() {
        val work = Randomizer.createProfile("work", "Work Profile")
        val cfg = AppConfig.defaultConfig().copy(
            customProfiles = listOf(work),
            targetPackages = setOf("com.a", "com.b"),
            appProfileMap = mapOf("com.a" to "work"),
            themeMode = ThemeMode.SAPPHIRE,
            pureOledBlack = true
        )
        val back = roundTrip(cfg)
        assertEquals(cfg.targetPackages, back.targetPackages)
        assertEquals(cfg.appProfileMap, back.appProfileMap)
        assertEquals(ThemeMode.SAPPHIRE, back.themeMode)
        assertTrue(back.pureOledBlack)
        assertEquals(cfg.globalProfile.values, back.globalProfile.values)
        assertEquals(cfg.globalProfile.enabledFields, back.globalProfile.enabledFields)
        assertEquals(work.values, back.customProfiles.single().values)
        assertEquals("work", back.resolveProfileForPackage("com.a")!!.id)
        assertEquals("global", back.resolveProfileForPackage("com.b")!!.id)
        assertNull(back.resolveProfileForPackage("com.not.targeted"))
    }

    @Test
    fun pinnedFieldsSurviveRoundTrip() {
        val p = Randomizer.createProfile("p", "P").copy(
            pinnedFields = setOf(FieldKey.IMEI, FieldKey.ANDROID_ID)
        )
        val back = SpoofProfile.fromJson(JSONObject(p.toJson().toString()))
        assertEquals(setOf(FieldKey.IMEI, FieldKey.ANDROID_ID), back.pinnedFields)
    }

    @Test
    fun unknownFieldNamesAreDroppedNotCrashed() {
        val json = JSONObject()
            .put("id", "x")
            .put("values", JSONObject().put("BOGUS", "1").put("IMEI", "490154203237518"))
            .put("enabledFields", org.json.JSONArray().put("BOGUS").put("IMEI"))
        val p = SpoofProfile.fromJson(json)
        assertEquals(setOf(FieldKey.IMEI), p.enabledFields)
        assertEquals("490154203237518", p.valueOf(FieldKey.IMEI))
        assertEquals(1, p.values.size)
    }

    @Test
    fun danglingProfileReferenceFallsBackToGlobal() {
        val cfg = AppConfig.defaultConfig().copy(
            targetPackages = setOf("com.a"),
            appProfileMap = mapOf("com.a" to "deleted-profile")
        )
        assertEquals("global", cfg.resolveProfileForPackage("com.a")!!.id)
    }

    @Test
    fun legacyAmoledThemeMapsToObsidianWithOledFlag() {
        val back = AppConfig.fromJson(JSONObject().put("themeMode", "amoled"))
        assertEquals(ThemeMode.OBSIDIAN, back.themeMode)
        assertTrue(back.pureOledBlack)
        assertFalse(back.useDynamicColors)
    }
}
