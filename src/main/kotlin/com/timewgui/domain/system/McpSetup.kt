package com.timewgui.domain.system

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

/** An AI app that Settings explains how to connect. [OTHER] stands for all that aren't listed. */
enum class AiApp(val label: String) {
    CLAUDE_CODE("Claude Code"),
    CLAUDE_DESKTOP("Claude Desktop"),
    CODEX("Codex"),
    CURSOR("Cursor (Grok Build)"),
    COPILOT("VS Code (Copilot)"),
    OPENCODE("OpenCode"),
    ANTIGRAVITY("Antigravity"),
    OTHER("Other"),
}

/** A [text] to copy, and in [hint] where it goes. It is a command for a terminal, or else JSON for a settings file. */
class SetupText(val hint: String, val text: String, val isCommand: Boolean)

/**
 * What the user gives an AI app so that it can start this app as its MCP server.
 *
 * @param executable the installed app, or null if this copy isn't one; see [packagedExecutable]
 * @param environment how this app finds its database, see [databaseEnvironment]: an AI app wouldn't pass it on by itself
 */
class McpSetup(private val executable: String?, private val environment: Map<String, String>, private val windows: Boolean) {

    /** How to connect [ai], or null if this copy isn't installed. */
    fun textFor(ai: AiApp): SetupText? {
        val app = executable ?: return null
        return when (ai) {
            AiApp.CLAUDE_CODE -> command(app, "claude mcp add --scope user timewgui", "-e")
            AiApp.CODEX -> command(app, "codex mcp add timewgui", "--env", "The Codex app and its editor extension then have it too.")
            AiApp.OPENCODE -> command(app, "opencode mcp add timewgui", "--env")
            AiApp.CLAUDE_DESKTOP -> json(app, "In Claude, open Settings, Developer, Edit Config. Add this to the file, then quit Claude and open it again.")
            AiApp.CURSOR -> json(app, "Add this to ${homeFile(".cursor", "mcp.json")}, then restart the app.")
            AiApp.COPILOT -> json(app, "Add this to ${homeFile(".copilot", "mcp-config.json")}. VS Code and Copilot CLI both read it.") {
                put("type", "local")
                putJsonArray("tools") { add("*") }
            }
            AiApp.ANTIGRAVITY -> json(app, "Add this to ${homeFile(".gemini", "config", "mcp_config.json")}, then restart the app.")
            AiApp.OTHER -> json(app, "Most AI apps take this in their MCP settings. Some call \u201CmcpServers\u201D something else.")
        }
    }

    /** PowerShell can drop the bare `--`, and the AI app then takes `--mcp` for its own option. */
    private fun command(app: String, add: String, envOption: String, alsoFor: String? = null): SetupText {
        val env = environment.map { (name, value) -> " $envOption " + quoted("$name=$value") }.joinToString("")
        val where = if (windows) "Run this command in Command Prompt, not in PowerShell." else "Run this command in a terminal."
        return SetupText(listOfNotNull(where, alsoFor).joinToString(" "), "$add$env -- ${quoted(app)} --mcp", isCommand = true)
    }

    private fun json(app: String, hint: String, extra: JsonObjectBuilder.() -> Unit = {}): SetupText {
        val setup = buildJsonObject {
            putJsonObject("mcpServers") {
                putJsonObject("timewgui") {
                    put("command", app)
                    putJsonArray("args") { add("--mcp") }
                    if (environment.isNotEmpty()) putJsonObject("env") { environment.forEach { (name, value) -> put(name, value) } }
                    extra()
                }
            }
        }
        val merge = "If it already has \u201CmcpServers\u201D, add only the \u201Ctimewgui\u201D part."
        return SetupText("$hint $merge", IndentedJson.encodeToString(JsonObject.serializer(), setup), isCommand = false)
    }

    /** A file in the user's home folder, as the user would type it. */
    private fun homeFile(vararg path: String): String =
        if (windows) """%USERPROFILE%\${path.joinToString("\\")}""" else "~/${path.joinToString("/")}"

    /** Leaves alone what a shell takes literally. */
    private fun quoted(argument: String): String = when {
        argument.all { it.isLetterOrDigit() || it in if (windows) """_-.:=\/""" else "_-.:=/+,@%" } -> argument
        // A backslash at the end would escape the closing quote
        windows -> "\"$argument${argument.takeLastWhile { it == '\\' }}\""
        else -> "'${argument.replace("'", "'\\''")}'"
    }

    companion object {
        private val IndentedJson = Json {
            prettyPrint = true
            prettyPrintIndent = "  "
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
