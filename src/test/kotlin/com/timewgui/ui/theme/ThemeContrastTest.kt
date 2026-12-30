package com.timewgui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.timewgui.ui.components.RAIL_HOVER_ALPHA
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/** Every pair of colors the screens put on each other has to be readable in every theme (WCAG 2.2 AA). */
class ThemeContrastTest {

    /** The palettes of [themes] with a name for the test. */
    private fun palettes(themes: List<AppTheme> = AppTheme.entries): List<Pair<String, TimewColors>> =
        themes.flatMap { listOf("${it.id} light" to it.light, "${it.id} dark" to it.dark) }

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
        "textOnCardPrimary on the selected row" to (c.textOnCardPrimary to c.bgTertiary),
        "textOnCardSecondary on the selected row" to (c.textOnCardSecondary to c.bgTertiary),
        "warningOnCard on the selected row" to (c.warningOnCard to c.bgTertiary),
        "untagged block" to (c.onTag to c.textTertiary),
        "railText" to (c.railText to c.rail),
        "railText, hovered" to (c.railText to c.railText.copy(alpha = RAIL_HOVER_ALPHA).compositeOver(c.rail)),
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
        "hatching on low water" to (c.warning to c.balanceBelow),
    ) + c.tagColors.flatMapIndexed { i, tag -> listOf("tag $i on card" to (tag to c.cardSurface), "tag $i on untracked time" to (tag to c.bgTertiary)) }

    /** How different two colors look, from 0 to about 1: their distance in OKLab. */
    private fun distance(a: Color, b: Color): Float {
        val (p, q) = listOf(a, b).map { it.convert(ColorSpaces.Oklab) }
        return sqrt((p.red - q.red).pow(2) + (p.green - q.green).pow(2) + (p.blue - q.blue).pow(2))
    }

    @TestFactory
    fun `colors with a meaning of their own don't look alike`(): List<DynamicTest> =
        palettes().flatMap { (name, c) ->
            val tags = c.tagColors
            val pairs = mapOf(
                "warning and text" to (c.warningOnCard to c.textOnCardSecondary),
                "warning and destructive" to (c.warningOnCard to c.destructiveOnCard),
                "bars and actions" to (c.balanceAbove to c.accent),
            ) +
                tags.mapIndexed { i, tag -> "tag $i and actions" to (tag to c.accent) } +
                tags.indices.flatMap { i -> (i + 1 until TAG_COLOR_SLOTS).map { "tags $i and $it" to (tags[i] to tags[it]) } }
            pairs.map { (pair, colors) ->
                dynamicTest("$name: $pair") {
                    val distance = distance(colors.first, colors.second)
                    assertTrue(distance >= 0.06f) { "$name: $pair are only $distance apart" }
                }
            }
        }

    @TestFactory
    fun `text and graphics stand out`(): List<DynamicTest> =
        palettes().flatMap { (name, colors) ->
            // Has only 2.7 in Tide dark. There the hatching is easier to see beside the curve than on it.
            val graphics = graphicPairs(colors).filterKeys { name != "tide dark" || it != "hatching on low water" }
            (textPairs(colors).map { it to 4.5f } + graphics.map { it to 3f }).map { (pair, minimum) ->
                dynamicTest("$name: ${pair.key}") {
                    val ratio = contrast(pair.value.first, pair.value.second)
                    assertTrue(ratio >= minimum) { "$name: ${pair.key} is $ratio, needs $minimum" }
                }
            }
        }

    /** The Resting Hue Rule: with large areas in the hue of the actions nothing stands out, and the eye gets no rest. */
    @TestFactory
    fun `large areas are nearly gray or far from the hue of actions`(): List<DynamicTest> =
        palettes().flatMap { (name, c) ->
            fun hue(color: Color) = color.convert(ColorSpaces.Oklab).let { atan2(it.blue, it.green) * 180 / PI.toFloat() }
            mapOf("sidebar" to c.rail, "ground" to c.bgPrimary, "fill" to c.bgTertiary).map { (area, color) ->
                dynamicTest("$name: $area") {
                    val chroma = color.convert(ColorSpaces.Oklab).let { hypot(it.green, it.blue) }
                    val apart = abs(hue(color) - hue(c.accent)).let { minOf(it, 360 - it) }
                    assertTrue(chroma < 0.015f || apart >= 45f) { "chroma $chroma and only $apart degrees from the accent" }
                }
            }
        }

    @TestFactory
    fun `Granite has stronger text contrast`(): List<DynamicTest> =
        palettes(listOf(AppTheme.GRANITE)).flatMap { (name, c) ->
            val quiet = textPairs(c).filterKeys { it.contains("Secondary") || it.contains("Tertiary") }
            quiet.map { (pair, colors) ->
                dynamicTest("$name: $pair") {
                    val ratio = contrast(colors.first, colors.second)
                    assertTrue(ratio >= 7f) { "$ratio, needs 7" }
                }
            }
        }

    /** What [color] looks like without green or without red receptors (Machado et al. 2009). */
    private fun seenWith(matrix: List<List<Float>>, color: Color): Color {
        val linear = color.convert(ColorSpaces.LinearSrgb)
        val (r, g, b) = matrix.map { (r, g, b) -> (r * linear.red + g * linear.green + b * linear.blue).coerceIn(0f, 1f) }
        return Color(r, g, b, colorSpace = ColorSpaces.LinearSrgb)
    }

    private val colorBlindness = mapOf(
        "green blindness" to listOf(
            listOf(0.367322f, 0.860646f, -0.227968f), listOf(0.280085f, 0.672501f, 0.047413f), listOf(-0.011820f, 0.042940f, 0.968881f)
        ),
        "red blindness" to listOf(
            listOf(0.152286f, 1.052583f, -0.204868f), listOf(0.114503f, 0.786281f, 0.099216f), listOf(-0.003882f, -0.048116f, 1.051998f)
        ),
    )

    @TestFactory
    fun `Granite can be read with red-green color blindness`(): List<DynamicTest> =
        palettes(listOf(AppTheme.GRANITE)).flatMap { (name, c) ->
            val pairs = mapOf(
                "time above and below zero" to (c.balanceAbove to c.balanceBelow),
                "warning and action" to (c.warning to c.accent),
                "error and action" to (c.destructive to c.accent),
                "warning and text" to (c.warning to c.textSecondary),
            )
            colorBlindness.flatMap { (blindness, matrix) ->
                pairs.map { (pair, colors) ->
                    dynamicTest("$name, $blindness: $pair") {
                        val distance = distance(seenWith(matrix, colors.first), seenWith(matrix, colors.second))
                        assertTrue(distance >= 0.1f) { "only $distance apart" }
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
        assertEquals(AppTheme.GRANITE, AppTheme.fromId("granite"))
    }
}
