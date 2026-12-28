package com.timewgui.ui.components

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap

// These return Painter, not BitmapPainter. Otherwise Java loads Compose classes to check Main.kt, even for the MCP server.

fun loadAppIcon(): Painter? {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
    return stream?.use {
        BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap())
    }
}

/** Renders the elapsed time string as a menu-bar-sized image for the system tray icon. */
fun createTimerTrayIcon(timeText: String): Painter {
    val font = java.awt.Font("Menlo", java.awt.Font.BOLD, 11)
    val dummy = java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    val dg = dummy.createGraphics().also { it.font = font }
    val fm = dg.fontMetrics
    val textWidth = fm.stringWidth(timeText)
    dg.dispose()

    val pad = 4
    val w = textWidth + pad * 2
    val h = 22
    val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.font = font
    // On its own ground, as the panel or menu bar behind it can be light or dark
    g.color = java.awt.Color(0x0B, 0x3A, 0x4A)
    g.fillRoundRect(0, 1, w, h - 2, 8, 8)
    g.color = java.awt.Color.WHITE
    g.drawString(timeText, pad, (h + fm.ascent - fm.descent) / 2)
    g.dispose()

    val baos = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.write(img, "png", baos)
    return BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(baos.toByteArray()).toComposeImageBitmap())
}
