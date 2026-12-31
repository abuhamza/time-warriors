package com.timewgui.domain.system

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.timewgui.domain.text.ExplainedException
import com.timewgui.domain.text.Phrase

/**
 * Starts the app when the user logs in, through the entry that the system keeps for it. The entry is the
 * only record of the setting, so a change made outside the app shows here too.
 *
 * @param executable the installed app, or null if this copy isn't one; see [packagedExecutable]
 */
class LaunchAtLogin internal constructor(
    private val entry: LoginEntry,
    private val executable: String?
) {
    constructor() : this(loginEntryFor(System.getProperty("os.name")), packagedExecutable())

    /** False for a copy run from Gradle or a JAR: its process is `java`, which alone starts nothing. */
    val canEnable: Boolean = executable != null

    suspend fun isEnabled(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching { entry.isEnabled() }
    }

    suspend fun enable(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { entry.enable(executable ?: throw ExplainedException(Phrase { it.errors.notInstalled })) }
    }

    suspend fun disable(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { entry.disable() }
    }
}

/** The jpackage launcher sets this property to its own path. */
internal fun packagedExecutable(): String? = System.getProperty("jpackage.app-path")

private fun loginEntryFor(osName: String): LoginEntry {
    val os = osName.lowercase()
    val home = System.getProperty("user.home")
    return when {
        os.contains("mac") -> launchAgent(File(home, "Library/LaunchAgents"))
        os.startsWith("windows") -> RegistryEntry()
        else -> autostartEntry(autostartDir(System.getenv("XDG_CONFIG_HOME"), home))
    }
}

/** What the system starts at login. The methods throw if the system refuses. */
internal interface LoginEntry {
    fun isEnabled(): Boolean
    fun enable(executable: String)
    fun disable()
}

/** An entry that is a file: a macOS Launch Agent or an XDG autostart entry. */
internal class FileEntry(
    private val file: File,
    private val content: (executable: String) -> String,
    private val isActive: (content: String) -> Boolean = { true }
) : LoginEntry {

    override fun isEnabled(): Boolean = file.exists() && isActive(file.readText())

    override fun enable(executable: String) {
        val dir = file.parentFile
        if (!dir.isDirectory && !dir.mkdirs()) throw ExplainedException(Phrase { it.errors.folderNotCreated("$dir") })
        file.writeText(content(executable))
    }

    override fun disable() {
        if (file.exists() && !file.delete()) throw ExplainedException(Phrase { it.errors.fileNotDeleted("$file") })
    }
}

// ---- macOS ----

internal fun launchAgent(dir: File) = FileEntry(File(dir, "com.timewgui.plist"), ::launchAgentPlist)

internal fun launchAgentPlist(executable: String): String {
    val path = executable.replace("&", "&amp;").replace("<", "&lt;")
    return """
        |<?xml version="1.0" encoding="UTF-8"?>
        |<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        |<plist version="1.0">
        |<dict>
        |    <key>Label</key>
        |    <string>com.timewgui</string>
        |    <key>ProgramArguments</key>
        |    <array>
        |        <string>$path</string>
        |    </array>
        |    <key>RunAtLoad</key>
        |    <true/>
        |    <key>KeepAlive</key>
        |    <false/>
        |</dict>
        |</plist>
    """.trimMargin()
}

// ---- Linux ----

internal fun autostartEntry(dir: File) = FileEntry(File(dir, "com.timewgui.desktop"), ::desktopEntry, ::isDesktopEntryActive)

/** The XDG specification says to ignore a relative path. */
internal fun autostartDir(xdgConfigHome: String?, home: String): File {
    val config = xdgConfigHome?.let(::File)?.takeIf { it.isAbsolute } ?: File(home, ".config")
    return File(config, "autostart")
}

internal fun desktopEntry(executable: String): String = """
    |[Desktop Entry]
    |Type=Application
    |Name=TimewGUI
    |Comment=A modern desktop GUI for Timewarrior
    |Exec=${desktopExec(executable)}
    |Terminal=false
    |
""".trimMargin()

/** Escapes twice, as the specification asks: for the quoted argument, then for the value of a key. */
internal fun desktopExec(executable: String): String {
    val argument = executable
        .replace(Regex("""["`$\\]""")) { "\\" + it.value }
        .replace("%", "%%")
    return "\"$argument\"".replace("\\", "\\\\")
}

/** Desktop settings may switch an entry off with one of these keys instead of deleting it. */
internal fun isDesktopEntryActive(content: String): Boolean =
    content.lines().map { it.replace(" ", "") }.none { it == "Hidden=true" || it == "X-GNOME-Autostart-enabled=false" }

// ---- Windows ----

internal class CommandResult(val exitCode: Int, val output: String)

/** A value under the `Run` key of the current user. */
internal class RegistryEntry(private val reg: (List<String>) -> CommandResult = ::runReg) : LoginEntry {

    override fun isEnabled(): Boolean {
        if (reg(listOf("query", RUN_KEY, "/v", VALUE_NAME)).exitCode != 0) return false
        val approval = reg(listOf("query", APPROVED_KEY, "/v", VALUE_NAME))
        return approval.exitCode != 0 || !isSwitchedOff(approval.output)
    }

    override fun enable(executable: String) {
        // The value needs quotes because of paths such as C:\Program Files; \" passes them through to reg.
        change("add", RUN_KEY, "/v", VALUE_NAME, "/t", "REG_SZ", "/d", "\\\"$executable\\\"", "/f")
        // Otherwise an entry switched off in Task Manager would stay off
        deleteValue(APPROVED_KEY)
    }

    override fun disable() = deleteValue(RUN_KEY)

    /** `reg delete` fails if there is nothing to delete, so look first. */
    private fun deleteValue(key: String) {
        if (reg(listOf("query", key, "/v", VALUE_NAME)).exitCode == 0) {
            change("delete", key, "/v", VALUE_NAME, "/f")
        }
    }

    private fun change(vararg args: String) {
        val result = reg(args.toList())
        if (result.exitCode == 0) return
        val output = result.output.trim()
        throw ExplainedException(Phrase { texts -> output.ifEmpty { texts.errors.registryFailed(result.exitCode) } })
    }

    companion object {
        private const val VALUE_NAME = "TimewGUI"
        const val RUN_KEY = """HKCU\Software\Microsoft\Windows\CurrentVersion\Run"""

        /** Where Task Manager and Settings record that the user switched an entry off. */
        const val APPROVED_KEY = """HKCU\Software\Microsoft\Windows\CurrentVersion\Explorer\StartupApproved\Run"""
    }
}

/** Task Manager stores bytes such as `030000...`; an odd first byte means off. */
internal fun isSwitchedOff(regOutput: String): Boolean {
    val firstByte = Regex("""REG_BINARY\s+([0-9A-Fa-f]{2})""").find(regOutput) ?: return false
    return firstByte.groupValues[1].toInt(16) % 2 == 1
}

private fun runReg(args: List<String>): CommandResult {
    val process = ProcessBuilder(listOf("reg") + args).redirectErrorStream(true).start()
    process.outputStream.close()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    return CommandResult(process.waitFor(), output)
}
