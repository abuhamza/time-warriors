package com.timewgui.domain.export

import kotlin.test.Test
import kotlin.test.assertEquals

class VisualTextTest {
    private fun visual(text: String) = toVisualText(text) { it != '仕'.code }

    @Test
    fun `leaves left-to-right text alone`() {
        assertEquals("Büro 🚀 a → b", visual("Büro 🚀 a → b"))
    }

    @Test
    fun `joins Arabic letters and orders them for drawing`() {
        // ain initial, meem medial, lam final
        assertEquals("\uFEDE\uFEE4\uFECB", visual("عمل"))
        // seen initial, lam-alef final, meem isolated
        assertEquals("\uFEE1\uFEFC\uFEB3", visual("سلام"))
    }

    @Test
    fun `keeps Latin words and numbers readable inside right-to-left text`() {
        assertEquals("(API 2) הדובע", visual("עבודה (API 2)"))
        assertEquals("work הדובע", visual("work עבודה"))
    }

    @Test
    fun `replaces what cannot be drawn and drops invisible characters`() {
        assertEquals("a□b□c", visual("a\nb仕c"))
        assertEquals("❤ab", visual("❤\uFE0Fa\u200Bb"))
    }

    @Test
    fun `composes decomposed accents`() {
        assertEquals("é", visual("e\u0301"))
    }
}
