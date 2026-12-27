package com.timewgui.domain.idle

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/** Reads how long the user has been away, with the source that fits the desktop. */
class IdleDetector(private val readIdleMillis: () -> Long? = idleReaderFor(currentIdleSource())) {

    /** Null if this desktop doesn't tell the idle time, which is not the same as 0, "active right now". */
    suspend fun getIdleSeconds(): Long? = withContext(Dispatchers.IO) {
        try {
            readIdleMillis()?.let { it / 1000L }
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null // JNA or a system library, such as libXss, is missing
        }
    }
}

internal enum class IdleSource { MACOS, WINDOWS, X11, GNOME_WAYLAND, NONE }

internal fun currentIdleSource(): IdleSource = idleSourceFor(System.getProperty("os.name"), System.getenv())

internal fun idleSourceFor(osName: String, env: Map<String, String>): IdleSource {
    val os = osName.lowercase()
    // XWayland only sees the input of X11 windows, so under Wayland its idle time is wrong.
    val isWayland = env["XDG_SESSION_TYPE"] == "wayland" || !env["WAYLAND_DISPLAY"].isNullOrEmpty()
    return when {
        os.contains("mac") -> IdleSource.MACOS
        os.startsWith("windows") -> IdleSource.WINDOWS
        !isWayland && !env["DISPLAY"].isNullOrEmpty() -> IdleSource.X11
        // A list such as "ubuntu:GNOME"
        isWayland && "GNOME" in env["XDG_CURRENT_DESKTOP"].orEmpty().split(":") -> IdleSource.GNOME_WAYLAND
        else -> IdleSource.NONE
    }
}

private fun idleReaderFor(source: IdleSource): () -> Long? = when (source) {
    IdleSource.MACOS -> ::readMacIdleMillis
    IdleSource.WINDOWS -> ::readWindowsIdleMillis
    IdleSource.X11 -> ::readX11IdleMillis
    IdleSource.GNOME_WAYLAND -> ::readGnomeIdleMillis
    IdleSource.NONE -> { -> null }
}

/** Parses `HIDIdleTime` from `ioreg`. A failure counts as "active". */
private fun readMacIdleMillis(): Long =
    try {
        val process = ProcessBuilder("ioreg", "-c", "IOHIDSystem", "-d", "4")
            .redirectErrorStream(true)
            .start()

        val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        process.waitFor()

        parseIoregIdleNanos(output) / 1_000_000L
    } catch (_: Exception) {
        0L
    }

/** `HIDIdleTime` is in nanoseconds. */
internal fun parseIoregIdleNanos(output: String): Long {
    // Matches: "HIDIdleTime" = 1234567890
    val regex = Regex(""""HIDIdleTime"\s*=\s*(\d+)""")
    val match = regex.find(output) ?: return 0L
    return match.groupValues[1].toLongOrNull() ?: 0L
}

/** Asks GNOME Shell over the session bus. */
private fun readGnomeIdleMillis(): Long? {
    val process = ProcessBuilder(
        "gdbus", "call", "--session", "--timeout", "5",
        "--dest", "org.gnome.Mutter.IdleMonitor",
        "--object-path", "/org/gnome/Mutter/IdleMonitor/Core",
        "--method", "org.gnome.Mutter.IdleMonitor.GetIdletime"
    )
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()

    val output = process.inputStream.bufferedReader().use { it.readText() }
    return if (process.waitFor() == 0) parseGdbusIdleMillis(output) else null
}

internal fun parseGdbusIdleMillis(output: String): Long? {
    // Matches: (uint64 1234567,)
    val match = Regex("""\(uint64 (\d+),\)""").find(output) ?: return null
    return match.groupValues[1].toLongOrNull()
}
