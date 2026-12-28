package com.timewgui.domain.system

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

/**
 * What the user gives an AI app so that it can start this app as its MCP server.
 *
 * @param executable the installed app, or null if this copy isn't one; see [packagedExecutable]
 * @param timewarriorDb the database this app uses, if it isn't the usual one: an AI app wouldn't pass it on by itself
 */
class McpSetup(executable: String?, timewarriorDb: String?, private val windows: Boolean) {
    private val database = timewarriorDb?.ifEmpty { null }

    /** The command that adds it to Claude Code, or null if this copy isn't installed. */
    val claudeCode: String? = executable?.let { app ->
        val env = database?.let { " -e " + quoted("TIMEWARRIORDB=$it") }.orEmpty()
        "claude mcp add --scope user timewgui$env -- ${quoted(app)} --mcp"
    }

    /** Where to run [claudeCode]. PowerShell can drop its bare `--`, and `claude` then takes `--mcp` for its own option. */
    val claudeCodeHint: String =
        if (windows) "Run this command in Command Prompt, not in PowerShell." else "Run this command in a terminal."

    /** The JSON that most other AI apps take, or null if this copy isn't installed. */
    val otherApps: String? = executable?.let { app ->
        val setup = buildJsonObject {
            putJsonObject("mcpServers") {
                putJsonObject("timewgui") {
                    put("command", app)
                    putJsonArray("args") { add("--mcp") }
                    database?.let { putJsonObject("env") { put("TIMEWARRIORDB", it) } }
                }
            }
        }
        // On one line, but with spaces, where the display can wrap it. Line breaks in a value are escaped.
        SpacedJson.encodeToString(JsonObject.serializer(), setup).replace('\n', ' ')
    }

    /** Leaves alone what a shell takes literally. */
    private fun quoted(argument: String): String = when {
        argument.all { it.isLetterOrDigit() || it in if (windows) """_-.:=\/""" else "_-.:=/+,@%" } -> argument
        // A backslash at the end would escape the closing quote
        windows -> "\"$argument${argument.takeLastWhile { it == '\\' }}\""
        else -> "'${argument.replace("'", "'\\''")}'"
    }

    companion object {
        private val SpacedJson = Json {
            prettyPrint = true
            prettyPrintIndent = ""
        }

        fun ofThisApp() = McpSetup(
            executable = packagedExecutable(),
            timewarriorDb = absoluteDatabase(System.getenv("TIMEWARRIORDB")),
            windows = System.getProperty("os.name").startsWith("Windows")
        )
    }
}

/** An AI app may start this one in another folder, where a relative path would lead elsewhere. Null if there is none. */
internal fun absoluteDatabase(path: String?): String? = path?.ifEmpty { null }?.let { File(it).absolutePath }
