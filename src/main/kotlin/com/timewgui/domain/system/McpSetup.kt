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
import com.timewgui.domain.text.AiSetupTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.Texts

/** An AI app that Settings explains how to connect. [OTHER] stands for all that aren't listed, so it has no [label]. */
enum class AiApp(private val label: String?) {
    CLAUDE_CODE("Claude Code"),
    CLAUDE_DESKTOP("Claude Desktop"),
    CODEX("Codex"),
    CURSOR("Cursor (Grok Build)"),
    COPILOT("VS Code (Copilot)"),
    OPENCODE("OpenCode"),
    ANTIGRAVITY("Antigravity"),
    OTHER(null);

    fun name(texts: Texts): String = label ?: texts.aiSetup.other
}

/** A [text] to copy, and in [hint] where it goes. It is a command for a terminal, or else JSON for a settings file. */
class SetupText(val hint: Phrase, val text: String, val isCommand: Boolean)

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
            AiApp.CODEX -> command(app, "codex mcp add timewgui", "--env") { it.codexToo }
            AiApp.OPENCODE -> command(app, "opencode mcp add timewgui", "--env")
            AiApp.CLAUDE_DESKTOP -> json(app, { it.claudeDesktop })
            AiApp.CURSOR -> json(app, { it.addTo(homeFile(".cursor", "mcp.json")) })
            AiApp.COPILOT -> json(app, { it.addToCopilot(homeFile(".copilot", "mcp-config.json")) }) {
                put("type", "local")
                putJsonArray("tools") { add("*") }
            }
            AiApp.ANTIGRAVITY -> json(app, { it.addTo(homeFile(".gemini", "config", "mcp_config.json")) })
            AiApp.OTHER -> json(app, { it.otherApps })
        }
    }

    /** PowerShell can drop the bare `--`, and the AI app then takes `--mcp` for its own option. */
    private fun command(app: String, add: String, envOption: String, alsoFor: (AiSetupTexts) -> String? = { null }): SetupText {
        val env = environment.map { (name, value) -> " $envOption " + quoted("$name=$value") }.joinToString("")
        val hint = Phrase {
            val where = if (windows) it.aiSetup.runInCommandPrompt else it.aiSetup.runInTerminal
            listOfNotNull(where, alsoFor(it.aiSetup)).joinToString(" ")
        }
        return SetupText(hint, "$add$env -- ${quoted(app)} --mcp", isCommand = true)
    }

    private fun json(app: String, hint: (AiSetupTexts) -> String, extra: JsonObjectBuilder.() -> Unit = {}): SetupText {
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
        return SetupText(Phrase { "${hint(it.aiSetup)} ${it.aiSetup.merge}" }, IndentedJson.encodeToString(JsonObject.serializer(), setup), isCommand = false)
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
