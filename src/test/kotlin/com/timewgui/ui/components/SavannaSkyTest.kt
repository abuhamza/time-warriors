package com.timewgui.ui.components

import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class SavannaSkyTest {

    @Test
    fun `midnight looks the same from both sides`() {
        assertEquals(savannaSkyAt(0f), savannaSkyAt(24f))
    }

    @Test
    fun `stars shine at night only`() {
        assertEquals(1f, savannaSkyAt(23f).stars)
        assertEquals(0f, savannaSkyAt(12f).stars)
        assertEquals(0f, savannaSkyAt(FIXED_HOUR).stars)
    }

    @Test
    fun `noon is brighter than dawn and dawn brighter than night`() {
        val (night, dawn, noon) = listOf(2f, 6.3f, 12.5f).map { savannaSkyAt(it).top.luminance() }
        assertTrue(night < dawn && dawn < noon)
    }

    @Test
    fun `the light changes gradually`() {
        for (minute in 0 until 24 * 60) {
            val step = abs(savannaSkyAt(minute / 60f).top.luminance() - savannaSkyAt((minute + 1) / 60f).top.luminance())
            assertTrue(step < 0.02f) { "Jump at minute $minute: $step" }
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
