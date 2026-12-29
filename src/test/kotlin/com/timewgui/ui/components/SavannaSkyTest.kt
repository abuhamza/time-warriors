package com.timewgui.ui.components

import androidx.compose.ui.graphics.luminance
import com.timewgui.ui.theme.AppTheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class SavannaSkyTest {

    private val both = listOf(false, true)

    @Test
    fun `midnight looks the same from both sides`() {
        both.forEach { dark -> assertEquals(savannaSkyAt(0f, dark), savannaSkyAt(24f, dark)) }
    }

    @Test
    fun `stars shine at night only, and not over a light page`() {
        assertEquals(1f, savannaSkyAt(23f, dark = true).stars)
        assertEquals(0f, savannaSkyAt(12f, dark = true).stars)
        assertEquals(0f, savannaSkyAt(FIXED_HOUR, dark = true).stars)
        assertEquals(0f, savannaSkyAt(23f, dark = false).stars)
    }

    @Test
    fun `noon is brighter than dawn and dawn brighter than night`() {
        both.forEach { dark ->
            val (night, dawn, noon) = listOf(2f, 6.5f, 12.5f).map { savannaSkyAt(it, dark).top.luminance() }
            assertTrue(night < dawn && dawn < noon)
        }
    }

    @Test
    fun `the sky stays close to the top bar above it, light or dark`() {
        both.forEach { dark ->
            val bar = AppTheme.SAVANNA.colors(dark).cardSurface.luminance() + 0.05f
            for (quarter in 0..96) {
                val sky = savannaSkyAt(quarter / 4f, dark).top.luminance() + 0.05f
                val ratio = maxOf(bar, sky) / minOf(bar, sky)
                assertTrue(ratio < 2.1f) { "dark=$dark at ${quarter / 4f}: $ratio" }
            }
        }
    }

    @Test
    fun `the light changes gradually`() {
        both.forEach { dark ->
            for (minute in 0 until 24 * 60) {
                val (now, next) = listOf(minute, minute + 1).map { savannaSkyAt(it / 60f, dark).top.luminance() }
                assertTrue(abs(now - next) < 0.02f) { "Jump at minute $minute: ${abs(now - next)}" }
            }
        }
    }

    @Test
    fun `sun by day and moon by night, both from rising to setting`() {
        assertEquals(true to 0f, skyBodyAt(6f))
        assertEquals(true to 1f, skyBodyAt(19.5f))
        assertEquals(false, skyBodyAt(19.6f).first)
        assertTrue(skyBodyAt(5.9f).second > 0.98f)
        val (isSun, way) = skyBodyAt(0.75f)
        assertEquals(false, isSun)
        assertEquals(0.5f, way, 0.001f)
    }
}
