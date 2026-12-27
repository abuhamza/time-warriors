package com.timewgui.domain.system

import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skiko.SystemTheme
import org.jetbrains.skiko.currentSystemTheme

/**
 * Whether the desktop is dark now, or null if it doesn't tell. Compose reads this only once, and on Linux not at all
 * where only the package for developers has the library it looks for. Each way to ask gets up to [limit].
 */
suspend fun readSystemIsDark(limit: Duration = 2.seconds): Boolean? = withContext(Dispatchers.IO) {
    val linux = System.getProperty("os.name", "").startsWith("Linux")
    (if (linux) readPortalIsDark(limit) ?: readGnomeIsDark(limit) else null) ?: when (runCatching { currentSystemTheme }.getOrNull()) {
        SystemTheme.DARK -> true
        SystemTheme.LIGHT -> false
        else -> null
    }
}

private fun readPortalIsDark(limit: Duration): Boolean? = run(
    limit,
    "gdbus", "call", "--session", "--timeout", "1",
    "--dest", "org.freedesktop.portal.Desktop",
    "--object-path", "/org/freedesktop/portal/desktop",
    "--method", "org.freedesktop.portal.Settings.Read", "org.freedesktop.appearance", "color-scheme"
)?.let(::parsePortalIsDark)

private fun readGnomeIsDark(limit: Duration): Boolean? =
    run(limit, "gsettings", "get", "org.gnome.desktop.interface", "color-scheme")?.let(::parseGnomeIsDark)

/** 1 is dark, 2 is light, and 0 is no preference, which is what light desktops usually say. */
internal fun parsePortalIsDark(output: String): Boolean? =
    Regex("""uint32 (\d+)""").find(output)?.groupValues?.get(1)?.let { it == "1" }

internal fun parseGnomeIsDark(output: String): Boolean? = when (output.trim().trim('\'')) {
    "prefer-dark" -> true
    "prefer-light", "default" -> false
    else -> null
}

/** The output of a command, or null if there is none, it fails or takes too long. */
private fun run(limit: Duration, vararg command: String): String? = runCatching {
    val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!process.waitFor(limit.inWholeMilliseconds, TimeUnit.MILLISECONDS)) {
        process.destroyForcibly()
        return null
    }
    process.inputStream.bufferedReader().use { it.readText() }.takeIf { process.exitValue() == 0 }
}.getOrNull()
