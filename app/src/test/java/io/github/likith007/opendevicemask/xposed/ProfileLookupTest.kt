package io.github.likith007.opendevicemask.xposed

import io.github.likith007.opendevicemask.model.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileLookupTest {

    private fun configJson(targets: Set<String>): String =
        AppConfig.defaultConfig().copy(targetPackages = targets).toJson().toString()

    @Test
    fun nullConfigIsUnavailableNotTarget() {
        assertTrue(resolveProfileLookup(null, "com.example.app") is ProfileLookup.Unavailable)
    }

    @Test
    fun blankConfigIsUnavailable() {
        assertTrue(resolveProfileLookup("   ", "com.example.app") is ProfileLookup.Unavailable)
    }

    @Test
    fun garbageConfigIsUnavailableSoPackageStaysRetryable() {
        assertTrue(resolveProfileLookup("not json at all", "com.example.app") is ProfileLookup.Unavailable)
    }

    @Test
    fun validConfigWithoutPackageIsNotTarget() {
        val raw = configJson(setOf("com.other.app"))
        assertEquals(ProfileLookup.NotTarget, resolveProfileLookup(raw, "com.example.app"))
    }

    @Test
    fun targetedPackageResolvesToGlobalProfile() {
        val raw = configJson(setOf("com.example.app"))
        val result = resolveProfileLookup(raw, "com.example.app")
        assertTrue(result is ProfileLookup.Found)
        assertEquals("global", (result as ProfileLookup.Found).profile.id)
    }

    @Test
    fun applyResultCleanOnlyWhenAtLeastOneHookRegisteredAndNoneFailed() {
        assertTrue(ApplyResult(hooked = 5, failed = 0).isClean)
        assertFalse(ApplyResult(hooked = 5, failed = 1).isClean)
        assertFalse(ApplyResult(hooked = 0, failed = 0).isClean)
        assertFalse(ApplyResult(hooked = 0, failed = 1).isClean)
    }
}
