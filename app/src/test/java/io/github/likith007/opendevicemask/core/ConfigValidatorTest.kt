package io.github.likith007.opendevicemask.core

import io.github.likith007.opendevicemask.core.ConfigValidator.ImportOutcome
import io.github.likith007.opendevicemask.model.AppConfig
import io.github.likith007.opendevicemask.model.FieldKey
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigValidatorTest {

    private fun baseJson(targets: Set<String> = setOf("com.example.app")): JSONObject =
        JSONObject(AppConfig.defaultConfig().copy(targetPackages = targets).toJson().toString())

    private fun rejected(raw: String): String {
        val out = ConfigValidator.validate(raw)
        assertTrue("expected rejection but got $out", out is ImportOutcome.Rejected)
        return (out as ImportOutcome.Rejected).reason
    }

    @Test
    fun emptyObjectIsRejectedInsteadOfWipingConfig() {
        assertTrue(rejected("{}").contains("globalProfile"))
    }

    @Test
    fun nonJsonIsRejected() {
        rejected("definitely not json")
        rejected("")
        rejected("[1,2,3]")
    }

    @Test
    fun oversizedImportIsRejected() {
        rejected("{" + " ".repeat(ConfigValidator.MAX_IMPORT_BYTES + 10) + "}")
    }

    @Test
    fun ownExportedDefaultConfigIsAccepted() {
        val out = ConfigValidator.validate(baseJson().toString())
        assertTrue("default config must validate: $out", out is ImportOutcome.Accepted)
        val cfg = (out as ImportOutcome.Accepted).config
        assertEquals(setOf("com.example.app"), cfg.targetPackages)
        assertTrue(out.warnings.isEmpty())
    }

    @Test
    fun invalidPackageNameIsRejected() {
        val json = baseJson()
        json.put("targetPackages", JSONArray().put("com.ok.app").put("../../etc/passwd"))
        assertTrue(rejected(json.toString()).contains("targetPackages[1]"))
    }

    @Test
    fun nullIdentifierValueIsRejected() {
        val json = baseJson()
        json.getJSONObject("globalProfile").getJSONObject("values").put(FieldKey.IMEI.name, JSONObject.NULL)
        assertTrue(rejected(json.toString()).contains("IMEI"))
    }

    @Test
    fun malformedIdentifiersAreRejected() {
        fun withValue(key: FieldKey, value: String): String {
            val json = baseJson()
            json.getJSONObject("globalProfile").getJSONObject("values").put(key.name, value)
            return json.toString()
        }
        rejected(withValue(FieldKey.IMEI, "490154203237519"))
        rejected(withValue(FieldKey.WIFI_MAC, "not-a-mac"))
        rejected(withValue(FieldKey.ANDROID_ID, "xyz"))
        rejected(withValue(FieldKey.DRM_ID, "abcd"))
        rejected(withValue(FieldKey.SECURITY_PATCH, "yesterday"))
        rejected(withValue(FieldKey.IMSI, "12"))
    }

    @Test
    fun blankIdentifierIsAllowed() {
        val json = baseJson()
        json.getJSONObject("globalProfile").getJSONObject("values").put(FieldKey.IMEI.name, "")
        assertTrue(ConfigValidator.validate(json.toString()) is ImportOutcome.Accepted)
    }

    @Test
    fun danglingProfileMappingIsDroppedWithWarning() {
        val json = baseJson(setOf("com.a"))
        json.put("appProfileMap", JSONObject().put("com.a", "ghost"))
        val out = ConfigValidator.validate(json.toString()) as ImportOutcome.Accepted
        assertTrue(out.config.appProfileMap.isEmpty())
        assertEquals(1, out.warnings.size)
    }

    @Test
    fun duplicateAndReservedCustomProfileIdsAreRejected() {
        val profile = baseJson().getJSONObject("globalProfile")
        val dup = baseJson().put("customProfiles", JSONArray()
            .put(JSONObject(profile.toString()).put("id", "x"))
            .put(JSONObject(profile.toString()).put("id", "x")))
        rejected(dup.toString())
        val reserved = baseJson().put("customProfiles", JSONArray()
            .put(JSONObject(profile.toString()).put("id", "global")))
        rejected(reserved.toString())
    }

    @Test
    fun tooManyTargetsAreRejected() {
        val arr = JSONArray()
        repeat(ConfigValidator.MAX_TARGETS + 1) { arr.put("com.app$it") }
        rejected(baseJson().put("targetPackages", arr).toString())
    }

    @Test
    fun packageNameRules() {
        assertTrue(ConfigValidator.isValidPackageName("io.github.likith007.opendevicemask"))
        assertTrue(ConfigValidator.isValidPackageName("com.a_b.c9"))
        assertTrue(!ConfigValidator.isValidPackageName("single"))
        assertTrue(!ConfigValidator.isValidPackageName("com..double"))
        assertTrue(!ConfigValidator.isValidPackageName("com.9start"))
        assertTrue(!ConfigValidator.isValidPackageName("com.has space"))
    }
}
