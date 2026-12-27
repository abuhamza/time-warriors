package com.timewgui.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Atkinson Hyperlegible is drawn so that similar characters (0/O, 1/l/I) can't be confused, which matters for figures.
 * It is bundled so that all three platforms show the same text.
 */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resource: String) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            resource = resource,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    }
)

private val Sans = variableFamily("fonts/AtkinsonHyperlegibleNext.ttf")
private val Mono = variableFamily("fonts/AtkinsonHyperlegibleMono.ttf")

private fun style(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)

/** One family in few, fixed sizes. `DESIGN.md` lists what each is for. */
val DefaultTypography = Typography(
    displayLarge = style(48, 52, FontWeight.Bold),
    displayMedium = style(34, 40, FontWeight.Bold),
    displaySmall = style(24, 30, FontWeight.Bold),
    headlineLarge = style(20, 26, FontWeight.Bold),
    headlineMedium = style(20, 26, FontWeight.Bold),
    headlineSmall = style(17, 22, FontWeight.Bold),
    titleLarge = style(17, 22, FontWeight.Bold),
    titleMedium = style(15, 20, FontWeight.Bold),
    titleSmall = style(15, 20, FontWeight.Bold),
    bodyLarge = style(15, 21),
    bodyMedium = style(14, 20),
    bodySmall = style(14, 20),
    labelLarge = style(14, 18, FontWeight.SemiBold),
    labelMedium = style(13, 16, FontWeight.Medium),
    labelSmall = style(12, 16, FontWeight.Medium),
)

/** Styles Material3 has no slot for. */
object TimewTypography {
    /** Times and durations: figures of equal width, so columns line up. */
    val monospace: TextStyle = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )

    /** The one leading figure of a screen. */
    val figure: TextStyle = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.02).em,
    )
}
