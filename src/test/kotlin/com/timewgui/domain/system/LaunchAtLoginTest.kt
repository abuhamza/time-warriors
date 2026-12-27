package com.timewgui.domain.system

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Nothing here touches the real login entries: the files are in [dir], and `reg` is [FakeRegistry]. */
class LaunchAtLoginTest {

    @TempDir
    lateinit var dir: File

    private val app = "/opt/timewgui/bin/TimewGUI"

    @Test
    fun `an autostart entry is created and removed`() = runTest {
        val autostart = File(dir, "config/autostart")
        val login = LaunchAtLogin(autostartEntry(autostart), app)
        assertTrue(login.canEnable)
        assertEquals(Result.success(false), login.isEnabled())

        login.enable().getOrThrow()
        assertEquals(Result.success(true), login.isEnabled())
        assertEquals(desktopEntry(app), File(autostart, "com.timewgui.desktop").readText())

        login.disable().getOrThrow()
        assertEquals(Result.success(false), login.isEnabled())
        assertEquals(emptyList(), autostart.list()?.toList())
        login.disable().getOrThrow() // nothing left to remove
    }

    @Test
    fun `a copy that is not installed registers nothing`() = runTest {
        val login = LaunchAtLogin(autostartEntry(dir), executable = null)
        assertFalse(login.canEnable)
        assertTrue(login.enable().isFailure)
        assertEquals(emptyList(), dir.list()?.toList())
    }

    @Test
    fun `a failed write is reported`() = runTest {
        val notADirectory = File(dir, "autostart").apply { writeText("") }
        val error = LaunchAtLogin(autostartEntry(notADirectory), app).enable().exceptionOrNull()
        assertEquals("could not create the folder $notADirectory", error?.message)
    }

    @Test
    fun `an entry switched off by the desktop settings is off`() = runTest {
        val login = LaunchAtLogin(autostartEntry(dir), app)
        login.enable().getOrThrow()
        val file = File(dir, "com.timewgui.desktop")
        file.appendText("X-GNOME-Autostart-enabled=false\n")
        assertEquals(Result.success(false), login.isEnabled())
        login.enable().getOrThrow()
        assertEquals(Result.success(true), login.isEnabled())
        file.appendText("Hidden = true\n")
        assertEquals(Result.success(false), login.isEnabled())
    }

    @Test
    fun `the autostart directory follows XDG_CONFIG_HOME`() {
        val home = File(dir, "home").path
        assertEquals(File(home, ".config/autostart"), autostartDir(null, home))
        assertEquals(File(home, ".config/autostart"), autostartDir("", home))
        assertEquals(File(home, ".config/autostart"), autostartDir("relative", home))
        assertEquals(File(dir, "xdg/autostart"), autostartDir(File(dir, "xdg").path, home))
    }

    @Test
    fun `Exec is quoted for paths with special characters`() {
        assertEquals(""""/opt/timewgui/bin/TimewGUI"""", desktopExec(app))
        assertEquals(""""/opt/My Apps/100%%/TimewGUI"""", desktopExec("/opt/My Apps/100%/TimewGUI"))
        assertEquals("\"/a\\\\\"b/\\\\\$c/\\\\`d/\\\\\\\\e\"", desktopExec("/a\"b/\$c/`d/\\e"))
    }

    @Test
    fun `the launch agent escapes the path for XML`() = runTest {
        val login = LaunchAtLogin(launchAgent(dir), "/Applications/R&D <1>/TimewGUI")
        login.enable().getOrThrow()
        assertContains(File(dir, "com.timewgui.plist").readText(), "<string>/Applications/R&amp;D &lt;1>/TimewGUI</string>")
        login.disable().getOrThrow()
        assertEquals(Result.success(false), login.isEnabled())
    }

    /** Answers like `reg`: exit code 1 for a missing value. */
    private class FakeRegistry(var refuse: Boolean = false) : (List<String>) -> CommandResult {
        val values = mutableMapOf<String, String>()
        val changes = mutableListOf<List<String>>()

        override fun invoke(args: List<String>): CommandResult {
            val key = args[1]
            assertEquals(listOf("/v", "TimewGUI"), args.subList(2, 4))
            if (args[0] == "query") {
                return values[key]?.let { CommandResult(0, "\r\n$key\r\n    TimewGUI    $it\r\n\r\n") }
                    ?: CommandResult(1, "ERROR: The system was unable to find the specified registry key or value.\r\n")
            }
            changes += args
            if (refuse) return CommandResult(1, "ERROR: Access is denied.\r\n")
            if (args[0] == "add") values[key] = "${args[5]}    ${args[7]}" else values.remove(key)
            return CommandResult(0, "The operation completed successfully.\r\n")
        }
    }

    private val exe = """C:\Program Files\TimewGUI\TimewGUI.exe"""

    @Test
    fun `a Run value is created and removed`() = runTest {
        val registry = FakeRegistry()
        val login = LaunchAtLogin(RegistryEntry(registry), exe)
        assertEquals(Result.success(false), login.isEnabled())

        login.enable().getOrThrow()
        assertEquals(Result.success(true), login.isEnabled())
        val data = """\"C:\Program Files\TimewGUI\TimewGUI.exe\""""
        assertEquals(
            listOf(listOf("add", RegistryEntry.RUN_KEY, "/v", "TimewGUI", "/t", "REG_SZ", "/d", data, "/f")),
            registry.changes
        )

        login.disable().getOrThrow()
        assertEquals(Result.success(false), login.isEnabled())
        login.disable().getOrThrow() // nothing left to remove
        assertEquals(2, registry.changes.size)
    }

    @Test
    fun `an entry switched off in Task Manager is off until enabled again`() = runTest {
        val registry = FakeRegistry()
        val login = LaunchAtLogin(RegistryEntry(registry), exe)
        login.enable().getOrThrow()
        registry.values[RegistryEntry.APPROVED_KEY] = "REG_BINARY    030000004A1B2C3D4E5FDA01"
        assertEquals(Result.success(false), login.isEnabled())
        login.enable().getOrThrow()
        assertEquals(Result.success(true), login.isEnabled())
        registry.values[RegistryEntry.APPROVED_KEY] = "REG_BINARY    020000000000000000000000"
        assertEquals(Result.success(true), login.isEnabled())
    }

    @Test
    fun `the message of reg is reported`() = runTest {
        val login = LaunchAtLogin(RegistryEntry(FakeRegistry(refuse = true)), exe)
        assertEquals("ERROR: Access is denied.", login.enable().exceptionOrNull()?.message)
    }
}
