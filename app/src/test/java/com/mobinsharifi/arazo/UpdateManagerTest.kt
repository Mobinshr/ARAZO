package com.mobinsharifi.arazo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    @Test
    fun newerVersionUsesNumericSemanticComparison() {
        assertTrue(UpdateManager.isNewerVersion("1.10.0", "1.9.9"))
        assertTrue(UpdateManager.isNewerVersion("1.0.1", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "1.0.1"))
    }

    @Test
    fun malformedVersionsAreNotTreatedAsUpdates() {
        assertFalse(UpdateManager.isNewerVersion("latest", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0", "1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.0.1-beta", "1.0.0"))
    }

    @Test
    fun versionCodeMatchesGradleSemverFormula() {
        assertEquals(1_000_000L, UpdateManager.versionCodeForSemver("1.0.0"))
        assertEquals(1_001_007L, UpdateManager.versionCodeForSemver("1.1.7"))
        assertEquals(2_000_000L, UpdateManager.versionCodeForSemver("2.0.0"))
        assertEquals(2_000_003L, UpdateManager.versionCodeForSemver("2.0.3"))
    }

    @Test(expected = java.io.IOException::class)
    fun rejectsVersionCodesOutsideAndroidRange() { UpdateManager.versionCodeForSemver("1.1000.0") }

    @Test(expected = java.io.IOException::class)
    fun rejectsAnOverflowingVersionCode() { UpdateManager.versionCodeForSemver("3000.0.0") }

    @Test
    fun releaseNotesIncludeOnlyChangesSection() {
        val body = """
            ## Changes
            - Add the internal updater.
            - Verify downloaded APK with SHA-256.

            ## Release metadata
            App version: 1.0.1
            Package: com.mobinsharifi.arazo
        """.trimIndent()

        assertEquals(
            "- Add the internal updater.\n- Verify downloaded APK with SHA-256.",
            UpdateManager.extractReleaseNotes(body)
        )
    }

    @Test
    fun missingChangesSectionReturnsEmptyText() {
        assertEquals("", UpdateManager.extractReleaseNotes("App version: 1.0.1"))
    }
}
