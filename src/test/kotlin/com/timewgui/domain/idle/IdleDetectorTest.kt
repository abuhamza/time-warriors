package com.timewgui.domain.idle

import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IdleDetectorTest {

    private fun linux(vararg env: Pair<String, String>) = idleSourceFor("Linux", mapOf(*env))

    @Test
    fun `macOS and Windows are chosen by name`() {
        assertEquals(IdleSource.MACOS, idleSourceFor("Mac OS X", emptyMap()))
        assertEquals(IdleSource.WINDOWS, idleSourceFor("Windows 11", emptyMap()))
    }

    @Test
    fun `X11 works with any desktop`() {
        assertEquals(IdleSource.X11, linux("XDG_SESSION_TYPE" to "x11", "DISPLAY" to ":0", "XDG_CURRENT_DESKTOP" to "i3"))
        assertEquals(IdleSource.X11, linux("XDG_SESSION_TYPE" to "x11", "DISPLAY" to ":0", "XDG_CURRENT_DESKTOP" to "ubuntu:GNOME"))
        // Started with startx
        assertEquals(IdleSource.X11, linux("XDG_SESSION_TYPE" to "tty", "DISPLAY" to ":0"))
    }

    @Test
    fun `Wayland never uses the X11 display of XWayland`() {
        val wayland = arrayOf("XDG_SESSION_TYPE" to "wayland", "WAYLAND_DISPLAY" to "wayland-0", "DISPLAY" to ":0")
        assertEquals(IdleSource.GNOME_WAYLAND, linux(*wayland, "XDG_CURRENT_DESKTOP" to "GNOME"))
        assertEquals(IdleSource.GNOME_WAYLAND, linux(*wayland, "XDG_CURRENT_DESKTOP" to "ubuntu:GNOME"))
        assertEquals(IdleSource.NONE, linux(*wayland, "XDG_CURRENT_DESKTOP" to "KDE"))
        assertEquals(IdleSource.NONE, linux(*wayland))
        // Sway started from a text console
        assertEquals(IdleSource.NONE, linux("XDG_SESSION_TYPE" to "tty", "WAYLAND_DISPLAY" to "wayland-1", "DISPLAY" to ":0"))
    }

    @Test
    fun `no display means no source`() = assertEquals(IdleSource.NONE, linux())

    @Test
    fun `active and unavailable are different answers`() = runTest {
        assertEquals(0L, IdleDetector { 999L }.getIdleSeconds())
        assertEquals(61L, IdleDetector { 61_500L }.getIdleSeconds())
        assertNull(IdleDetector { null }.getIdleSeconds())
    }

    @Test
    fun `a missing command or library is unavailable`() = runTest {
        assertNull(IdleDetector { throw IOException("Cannot run program \"gdbus\"") }.getIdleSeconds())
        assertNull(IdleDetector { throw UnsatisfiedLinkError("libXss.so.1") }.getIdleSeconds())
    }

    @Test
    fun `gdbus output is parsed`() {
        assertEquals(1234567L, parseGdbusIdleMillis("(uint64 1234567,)\n"))
        assertEquals(0L, parseGdbusIdleMillis("(uint64 0,)\n"))
        assertNull(parseGdbusIdleMillis(""))
        assertNull(parseGdbusIdleMillis("('unexpected',)"))
    }

    @Test
    fun `ioreg output is parsed`() {
        assertEquals(5_000_000_000L, parseIoregIdleNanos("""  |   "HIDIdleTime" = 5000000000"""))
        assertEquals(0L, parseIoregIdleNanos("no such key"))
    }

    @Test
    fun `ticks survive the 32-bit wraparound`() {
        assertEquals(1_500L, elapsedTicks(now = 2_500, since = 1_000))
        // Past Int.MAX_VALUE, where the unsigned count turns negative in an Int
        assertEquals(20L, elapsedTicks(now = Int.MIN_VALUE + 10, since = Int.MAX_VALUE - 9))
        // Past 2^32, where the count starts again at 0
        assertEquals(15L, elapsedTicks(now = 5, since = -10))
    }

    @Test
    fun `input newer than the tick count is not idle`() = assertEquals(0L, elapsedTicks(now = 1_000, since = 1_016))
}
