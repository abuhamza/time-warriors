package com.timewgui

import java.io.File
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/** Tests clear and overwrite settings, so they must never get at those of the user. */
class PreferencesIsolationTest {

    @Test
    fun `tests don't use the preferences of the user`() {
        if (System.getProperty("os.name") == "Linux") {
            val userRoot = assertNotNull(System.getProperty("java.util.prefs.userRoot"), "run the tests with Gradle")
            assertNotEquals(File(System.getProperty("user.home")).canonicalFile, File(userRoot).canonicalFile)
        } else {
            assertIs<InMemoryPreferences>(Preferences.userRoot())
        }
    }
}
