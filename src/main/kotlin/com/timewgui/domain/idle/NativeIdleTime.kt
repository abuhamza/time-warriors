package com.timewgui.domain.idle

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary

// ---- Windows ----

@Structure.FieldOrder("cbSize", "dwTime")
internal class LastInputInfo : Structure() {
    @JvmField var cbSize: Int = 8
    @JvmField var dwTime: Int = 0
}

@Suppress("FunctionName")
internal interface User32 : StdCallLibrary {
    fun GetLastInputInfo(info: LastInputInfo): Boolean
}

@Suppress("FunctionName")
internal interface Kernel32 : StdCallLibrary {
    fun GetTickCount(): Int
}

private val user32 by lazy { Native.load("user32", User32::class.java) }
private val kernel32 by lazy { Native.load("kernel32", Kernel32::class.java) }

internal fun readWindowsIdleMillis(): Long? {
    val info = LastInputInfo()
    if (!user32.GetLastInputInfo(info)) return null
    return elapsedTicks(now = kernel32.GetTickCount(), since = info.dwTime)
}

/**
 * Milliseconds between two 32-bit tick counts, which start again at 0 every 49.7 days. The Int
 * subtraction overflows the same way and gives the right difference. A negative one means that
 * [since] is slightly ahead of [now]: input arrived just now.
 */
internal fun elapsedTicks(now: Int, since: Int): Long = (now - since).coerceAtLeast(0).toLong()

// ---- X11 ----

@Structure.FieldOrder("window", "state", "kind", "tilOrSince", "idle", "eventMask")
internal class XScreenSaverInfo(memory: Pointer) : Structure(memory) {
    @JvmField var window = NativeLong()
    @JvmField var state: Int = 0
    @JvmField var kind: Int = 0
    @JvmField var tilOrSince = NativeLong()
    @JvmField var idle = NativeLong()
    @JvmField var eventMask = NativeLong()
}

@Suppress("FunctionName")
internal interface X11 : Library {
    fun XOpenDisplay(name: String?): Pointer?
    fun XDefaultRootWindow(display: Pointer): NativeLong
    fun XFree(data: Pointer): Int
    fun XCloseDisplay(display: Pointer): Int
}

@Suppress("FunctionName")
internal interface Xss : Library {
    fun XScreenSaverAllocInfo(): Pointer?
    fun XScreenSaverQueryInfo(display: Pointer, drawable: NativeLong, info: Pointer): Int
}

// The versioned names, because the plain ones only exist where the development packages are installed.
private val x11 by lazy { Native.load("libX11.so.6", X11::class.java) }
private val xss by lazy { Native.load("libXss.so.1", Xss::class.java) }

internal fun readX11IdleMillis(): Long? {
    val memory = xss.XScreenSaverAllocInfo() ?: return null
    try {
        val display = x11.XOpenDisplay(null) ?: return null
        try {
            // Returns 0 if the X server lacks the MIT-SCREEN-SAVER extension
            if (xss.XScreenSaverQueryInfo(display, x11.XDefaultRootWindow(display), memory) == 0) return null
            return XScreenSaverInfo(memory).apply { read() }.idle.toLong()
        } finally {
            x11.XCloseDisplay(display)
        }
    } finally {
        x11.XFree(memory)
    }
}
