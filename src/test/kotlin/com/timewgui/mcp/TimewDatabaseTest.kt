package com.timewgui.mcp

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class TimewDatabaseTest {

    @TempDir
    lateinit var home: File

    private fun folder(path: String) = File(home, path).apply { mkdirs() }

    @Test
    fun `TIMEWARRIORDB comes first`() {
        folder(".timewarrior")
        val chosen = folder("chosen")

        val database = TimewDatabase(mapOf("TIMEWARRIORDB" to chosen.path, "XDG_DATA_HOME" to home.path), home)

        assertEquals(chosen.path, database.label)
        assertTrue(database.exists)
    }

    @Test
    fun `the old folder comes before the new one`() {
        val old = folder(".timewarrior")
        folder(".local/share/timewarrior")

        assertEquals(old.path, TimewDatabase(emptyMap(), home).label)
    }

    @Test
    fun `without an old folder it is in the data folder`() {
        assertEquals(File(home, ".local/share/timewarrior").path, TimewDatabase(emptyMap(), home).label)

        val data = folder("data")
        assertEquals(File(data, "timewarrior").path, TimewDatabase(mapOf("XDG_DATA_HOME" to data.path), home).label)
    }

    @Test
    fun `a missing database is an error until the app has created it`() {
        val database = TimewDatabase(emptyMap(), home)

        assertFalse(database.exists)
        val error = assertFailsWith<ToolError> { database.requireExisting() }
        assertEquals("Timewarrior has no data in ${database.label}. Open TimewGUI once.", error.message)
        assertFalse(File(home, ".local").exists())

        folder(".local/share/timewarrior")
        assertTrue(database.exists)
        database.requireExisting()
    }

    @Test
    fun `a TIMEWARRIORDB that leads nowhere is named`() {
        val missing = File(home, "missing")

        val error = assertFailsWith<ToolError> { TimewDatabase(mapOf("TIMEWARRIORDB" to missing.path), home).requireExisting() }

        assertEquals(
            "Timewarrior has no data in $missing. Open TimewGUI once, or correct TIMEWARRIORDB in the setup of this server.",
            error.message
        )
    }
}
