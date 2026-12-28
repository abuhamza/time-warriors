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
 * @param environment how this app finds its database, see [databaseEnvironment]: an AI app wouldn't pass it on by itself
 */
class McpSetup(executable: String?, environment: Map<String, String>, private val windows: Boolean) {

    /** The command that adds it to Claude Code, or null if this copy isn't installed. */
    val claudeCode: String? = executable?.let { app ->
        val env = environment.map { (name, value) -> " -e " + quoted("$name=$value") }.joinToString("")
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
                    if (environment.isNotEmpty()) putJsonObject("env") { environment.forEach { (name, value) -> put(name, value) } }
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
            environment = databaseEnvironment(System::getenv),
            windows = System.getProperty("os.name").startsWith("Windows")
        )
    }
}

/**
 * The variables by which `timew` finds its data and settings, as far as [env] has them. Absolute, since an AI app may
 * start this one in another folder, where a relative path would lead elsewhere.
 */
internal fun databaseEnvironment(env: (String) -> String?): Map<String, String> {
    fun paths(vararg names: String) = names.toList()
        .mapNotNull { name -> env(name)?.ifEmpty { null }?.let { name to File(it).absolutePath } }.toMap()
    // timew ignores the others if it has the first one
    return paths("TIMEWARRIORDB").ifEmpty { paths("XDG_DATA_HOME", "XDG_CONFIG_HOME") }
}
