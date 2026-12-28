package com.timewgui.domain.system

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class McpSetupTest {

    private val linuxApp = "/opt/timewgui/bin/TimewGUI"
    private val macApp = "/Applications/My Apps/TimewGUI.app/Contents/MacOS/TimewGUI"
    private val windowsApp = """C:\Program Files\TimewGUI\TimewGUI.exe"""

    private fun setup(executable: String?, db: String? = null, windows: Boolean = false) =
        McpSetup(executable, db?.let { mapOf("TIMEWARRIORDB" to it) }.orEmpty(), windows)

    /** What an app with these variables passes on. */
    private fun passedOn(vararg variables: Pair<String, String>) = databaseEnvironment(mapOf(*variables)::get)

    private fun server(setup: McpSetup): JsonObject =
        Json.parseToJsonElement(setup.otherApps!!).jsonObject.getValue("mcpServers").jsonObject.getValue("timewgui").jsonObject

    @Test
    fun `a plain path stays plain`() {
        assertEquals("claude mcp add --scope user timewgui -- /opt/timewgui/bin/TimewGUI --mcp", setup(linuxApp).claudeCode)
        assertEquals(
            "claude mcp add --scope user timewgui -e TIMEWARRIORDB=/home/me/time -- /opt/timewgui/bin/TimewGUI --mcp",
            setup(linuxApp, "/home/me/time").claudeCode
        )
    }

    @Test
    fun `a path with spaces is quoted`() {
        assertEquals(
            "claude mcp add --scope user timewgui -- '/Applications/My Apps/TimewGUI.app/Contents/MacOS/TimewGUI' --mcp",
            setup(macApp).claudeCode
        )
        assertEquals(
            "claude mcp add --scope user timewgui -e 'TIMEWARRIORDB=/Users/me/My Time' -- " +
                "'/Applications/My Apps/TimewGUI.app/Contents/MacOS/TimewGUI' --mcp",
            setup(macApp, "/Users/me/My Time").claudeCode
        )
    }

    @Test
    fun `Windows gets double quotes`() {
        assertEquals(
            """claude mcp add --scope user timewgui -- "C:\Program Files\TimewGUI\TimewGUI.exe" --mcp""",
            setup(windowsApp, windows = true).claudeCode
        )
        assertEquals(
            """claude mcp add --scope user timewgui -e TIMEWARRIORDB=D:\time -- "C:\Program Files\TimewGUI\TimewGUI.exe" --mcp""",
            setup(windowsApp, """D:\time""", windows = true).claudeCode
        )
    }

    @Test
    fun `a backslash at the end doesn't escape the closing quote on Windows`() {
        assertEquals(
            """claude mcp add --scope user timewgui -e "TIMEWARRIORDB=D:\my time\\" -- D:\TimewGUI.exe --mcp""",
            setup("""D:\TimewGUI.exe""", """D:\my time\""", windows = true).claudeCode
        )
    }

    @Test
    fun `Windows users are told to avoid PowerShell`() {
        assertEquals("Run this command in Command Prompt, not in PowerShell.", setup(windowsApp, windows = true).claudeCodeHint)
        assertEquals("Run this command in a terminal.", setup(linuxApp).claudeCodeHint)
    }

    @Test
    fun `a relative database becomes absolute`() {
        val folder = System.getProperty("user.dir")
        for (name in listOf("TIMEWARRIORDB", "XDG_DATA_HOME", "XDG_CONFIG_HOME")) {
            assertEquals(mapOf(name to File(folder, "my time").path), passedOn(name to "my time"))
            val absolute = File("time").absolutePath
            assertEquals(mapOf(name to absolute), passedOn(name to absolute))
        }
    }

    @Test
    fun `an empty variable counts as none and doesn't become the current folder`() {
        val data = File("data").absolutePath
        assertEquals(emptyMap(), passedOn())
        assertEquals(emptyMap(), passedOn("TIMEWARRIORDB" to "", "XDG_DATA_HOME" to "", "XDG_CONFIG_HOME" to ""))
        assertEquals(mapOf("XDG_DATA_HOME" to data), passedOn("TIMEWARRIORDB" to "", "XDG_DATA_HOME" to data, "XDG_CONFIG_HOME" to ""))
    }

    @Test
    fun `the folders for data and settings are passed on, unless there is a TIMEWARRIORDB`() {
        val (data, config, db) = listOf("data", "config", "time").map { File(it).absolutePath }
        val both = arrayOf("XDG_DATA_HOME" to data, "XDG_CONFIG_HOME" to config)

        for (one in both) assertEquals(mapOf(one), passedOn(one))
        assertEquals(mapOf(*both), passedOn(*both))
        assertEquals(mapOf("TIMEWARRIORDB" to db), passedOn("TIMEWARRIORDB" to db, *both))
    }

    @Test
    fun `both setup texts have all variables`() {
        val setup = McpSetup(linuxApp, mapOf("XDG_DATA_HOME" to "/home/me/my data", "XDG_CONFIG_HOME" to "/home/me/config"), false)

        assertEquals(
            "claude mcp add --scope user timewgui -e 'XDG_DATA_HOME=/home/me/my data' -e XDG_CONFIG_HOME=/home/me/config -- " +
                "/opt/timewgui/bin/TimewGUI --mcp",
            setup.claudeCode
        )
        assertEquals(
            Json.parseToJsonElement("""{"XDG_DATA_HOME": "/home/me/my data", "XDG_CONFIG_HOME": "/home/me/config"}"""),
            server(setup)["env"]
        )
    }

    @Test
    fun `a single quote in a path is escaped`() {
        assertEquals(
            """claude mcp add --scope user timewgui -e 'TIMEWARRIORDB=/home/o'\''neil/time' -- '/home/o'\''neil/TimewGUI' --mcp""",
            setup("/home/o'neil/TimewGUI", "/home/o'neil/time").claudeCode
        )
    }

    @Test
    fun `other apps get JSON`() {
        assertEquals(
            """{ "mcpServers": { "timewgui": { "command": "/opt/timewgui/bin/TimewGUI", "args": [ "--mcp" ] } } }""",
            setup(linuxApp).otherApps
        )
        assertEquals(
            """{ "mcpServers": { "timewgui": { "command": "/opt/timewgui/bin/TimewGUI", "args": [ "--mcp" ], """ +
                """"env": { "TIMEWARRIORDB": "/home/me/time" } } } }""",
            setup(linuxApp, "/home/me/time").otherApps
        )
    }

    @Test
    fun `the JSON has the same paths for every system`() {
        listOf(linuxApp to "/home/me/time", macApp to "/Users/me/My Time", windowsApp to """D:\my "time"\""").forEach { (app, db) ->
            val server = server(setup(app, db))
            assertEquals(app, server.getValue("command").jsonPrimitive.content)
            assertEquals(db, server.getValue("env").jsonObject.getValue("TIMEWARRIORDB").jsonPrimitive.content)
            assertNull(server(setup(app))["env"])
        }
    }

    @Test
    fun `a copy that is not installed has nothing to set up`() {
        assertNull(setup(null, "/home/me/time").claudeCode)
        assertNull(setup(null, "/home/me/time").otherApps)
    }
}
