package io.github.likith007.opendevicemask

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards release constants and framework entrypoint metadata against regressions. */
class ReleaseMetadataTest {

    private fun read(path: String): String {
        val file = File(path)
        assertTrue("Missing expected source file: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun buildConfigHasV122IdentityAndOriginalPackage() {
        assertEquals("io.github.likith007.opendevicemask", BuildConfig.APPLICATION_ID)
        assertEquals(5, BuildConfig.VERSION_CODE)
        assertEquals("1.2.2", BuildConfig.VERSION_NAME)
    }

    @Test
    fun xposedEntrypointMetadataPointsAtRealClasses() {
        val legacy = read("src/main/assets/xposed_init").trim()
        val modern = read("src/main/resources/META-INF/xposed/java_init.list").trim()
        assertEquals("io.github.likith007.opendevicemask.xposed.LegacyMain", legacy)
        assertEquals("io.github.likith007.opendevicemask.xposed.ModuleMain", modern)
        assertTrue(File("src/main/kotlin/io/github/likith007/opendevicemask/xposed/LegacyMain.kt").isFile)
        assertTrue(File("src/main/kotlin/io/github/likith007/opendevicemask/xposed/ModuleMain.kt").isFile)
    }

    @Test
    fun modernModulePropDeclaresApi101ProtectiveMode() {
        val prop = read("src/main/resources/META-INF/xposed/module.prop")
        assertTrue(prop.contains("minApiVersion=101"))
        assertTrue(prop.contains("targetApiVersion=101"))
        assertTrue(prop.contains("exceptionMode=protective"))
    }

    @Test
    fun serviceLibraryIsPackagedForModernFrameworkBridge() {
        val gradle = read("build.gradle.kts")
        assertTrue(gradle.contains("implementation(\"io.github.libxposed:service:101.0.0\")"))
        assertFalse(gradle.contains("compileOnly(\"io.github.libxposed:service:"))
    }

    @Test
    fun manifestKeepsWidgetActionInternalAndHasNoInternetPermission() {
        val manifest = read("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("android:name=\".ui.tools.WidgetRandomizeReceiver\""))
        assertTrue(
            Regex("android:name=\"\\.ui\\.tools\\.WidgetRandomizeReceiver\"\\s+android:exported=\"false\"")
                .containsMatchIn(manifest)
        )
        assertFalse(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains(".ACTION_WIDGET_RANDOMIZE"))
    }
}
