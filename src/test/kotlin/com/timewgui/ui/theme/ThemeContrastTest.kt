package com.timewgui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/** Every pair of colors the screens put on each other has to be readable in every theme (WCAG 2.2 AA). */
class ThemeContrastTest {

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun textPairs(c: TimewColors) = mapOf(
        "textPrimary on bg" to (c.textPrimary to c.bgPrimary),
        "textPrimary on fill" to (c.textPrimary to c.bgTertiary),
        "textSecondary on bg" to (c.textSecondary to c.bgPrimary),
        "textSecondary on fill" to (c.textSecondary to c.bgTertiary),
        "textTertiary on bg" to (c.textTertiary to c.bgPrimary),
        "accentText on bg" to (c.accentText to c.bgPrimary),
        "destructive on bg" to (c.destructive to c.bgPrimary),
        "success on bg" to (c.success to c.bgPrimary),
        "warning on bg" to (c.warning to c.bgPrimary),
        "warning on fill" to (c.warning to c.bgTertiary),
        "textPrimary on popup" to (c.textPrimary to c.bgSecondary),
        "textSecondary on popup" to (c.textSecondary to c.bgSecondary),
        "accentText on popup" to (c.accentText to c.bgSecondary),
        "destructive on popup" to (c.destructive to c.bgSecondary),
        "onSelected" to (c.onSelected to c.selected),
        "selected as text on card" to (c.selected to c.cardSurface),
        "onAccent" to (c.onAccent to c.accent),
        "onDestructive" to (c.onDestructive to c.destructive),
        "textOnCardPrimary" to (c.textOnCardPrimary to c.cardSurface),
        "textOnCardSecondary" to (c.textOnCardSecondary to c.cardSurface),
        "textOnCardTertiary" to (c.textOnCardTertiary to c.cardSurface),
        "accentOnCard" to (c.accentOnCard to c.cardSurface),
        "successOnCard" to (c.successOnCard to c.cardSurface),
        "destructiveOnCard" to (c.destructiveOnCard to c.cardSurface),
        "warningOnCard" to (c.warningOnCard to c.cardSurface),
        "railText" to (c.railText to c.rail),
        "railTitle" to (c.railTitle to c.rail),
        "onRailSelected" to (c.onRailSelected to c.railSelected),
        // Material tints a control with its text color while the pointer is on it or it has the focus
        "onAccent, hovered" to (c.onAccent to c.onAccent.copy(alpha = 0.08f).compositeOver(c.accent)),
        "onAccent, focused" to (c.onAccent to c.onAccent.copy(alpha = 0.1f).compositeOver(c.accent)),
        "button text, focused" to (c.textPrimary to c.textPrimary.copy(alpha = 0.1f).compositeOver(c.bgTertiary)),
        "onDestructive, focused" to (c.onDestructive to c.onDestructive.copy(alpha = 0.1f).compositeOver(c.destructive)),
    ) + c.tagColors.mapIndexed { i, tag -> "tag $i" to (c.onTag to tag) }

    private fun graphicPairs(c: TimewColors) = mapOf(
        "balance line on bg" to (c.balanceLine to c.bgPrimary),
        "selected on bg" to (c.selected to c.bgPrimary),
        "railSelected on rail" to (c.railSelected to c.rail),
        "accent on bg" to (c.accent to c.bgPrimary),
        "dot frame on water" to (c.textPrimary to c.balanceAbove),
        "dot frame on low water" to (c.textPrimary to c.balanceBelow),
        "focus frame on fill" to (c.textPrimary to c.bgTertiary),
        "focus frame on selected" to (c.onSelected to c.selected),
        "bar frame on card" to (c.textOnCardTertiary to c.cardSurface),
    ) + c.tagColors.mapIndexed { i, tag -> "tag $i on card" to (tag to c.cardSurface) }

    @TestFactory
    fun `text and graphics stand out`(): List<DynamicTest> =
        AppTheme.entries.flatMap { theme ->
            listOf(false, true).flatMap { dark ->
                val colors = theme.colors(dark)
                val name = "${theme.id} ${if (dark) "dark" else "light"}"
                (textPairs(colors).map { it to 4.5f } + graphicPairs(colors).map { it to 3f }).map { (pair, minimum) ->
                    dynamicTest("$name: ${pair.key}") {
                        val ratio = contrast(pair.value.first, pair.value.second)
                        assertTrue(ratio >= minimum) { "$name: ${pair.key} is $ratio, needs $minimum" }
                    }
                }
            }
        }

    @Test
    fun `every theme has a color for each slot`() {
        AppTheme.entries.forEach { theme ->
            assertEquals(TAG_COLOR_SLOTS, theme.light.tagColors.distinct().size)
            assertEquals(TAG_COLOR_SLOTS, theme.dark.tagColors.distinct().size)
        }
    }

    @Test
    fun `unknown theme falls back to the default`() {
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId(null))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromId("gone"))
        assertEquals(AppTheme.SAVANNA, AppTheme.fromId("savanna"))
    }
}
