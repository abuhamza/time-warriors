package com.timewgui.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** CompositionLocal for [TimewColors]. Provided by [TimewGuiTheme]. */
val LocalTimewColors = compositionLocalOf<TimewColors> {
    error("No TimewColors provided. Wrap content in TimewGuiTheme.")
}

/** Number of tag colors every theme provides. Tags keep their slot when the theme changes. */
const val TAG_COLOR_SLOTS = 8

/**
 * All colors of one theme in one brightness. Every pair named here must stay readable (WCAG AA);
 * `ThemeContrastTest` checks that.
 *
 * A theme's cards may be light on a dark ground, so text and state colors exist twice:
 * the plain ones go on the backgrounds, the `...OnCard` ones on [cardSurface].
 */
data class TimewColors(
    val isDark: Boolean,
    /** Window ground. */
    val bgPrimary: Color,
    /** Popups, tooltips and other floating surfaces. */
    val bgSecondary: Color,
    /** Fill of inputs, secondary buttons and untracked time. */
    val bgTertiary: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    /** Fill of primary actions. Text on it uses [onAccent]. */
    val accent: Color,
    val onAccent: Color,
    /** Fill of what is chosen or switched on, so that it can't be taken for an action. Text on it uses [onSelected]. */
    val selected: Color,
    val onSelected: Color,
    /** The accent as text or icon on a background. */
    val accentText: Color,
    val success: Color,
    val destructive: Color,
    val onDestructive: Color,
    val warning: Color,
    val cardSurface: Color,
    val textOnCardPrimary: Color,
    val textOnCardSecondary: Color,
    val textOnCardTertiary: Color,
    val borderOnCard: Color,
    val accentOnCard: Color,
    val successOnCard: Color,
    val destructiveOnCard: Color,
    val warningOnCard: Color,
    /** Navigation sidebar. */
    val rail: Color,
    val railText: Color,
    val railTitle: Color,
    val railSelected: Color,
    val onRailSelected: Color,
    /** Overtime balance curve: fill above zero, fill below zero, line. */
    val balanceAbove: Color,
    val balanceBelow: Color,
    val balanceLine: Color,
    /** [TAG_COLOR_SLOTS] fills for tags. Text on them uses [onTag]. */
    val tagColors: List<Color>,
    val onTag: Color,
)

// ---- Tide: harbour tide table and nautical chart tints ----

private val TideLight = TimewColors(
    isDark = false,
    bgPrimary = Color(0xFFE3F1F5),
    bgSecondary = Color(0xFFF4FAFC),
    bgTertiary = Color(0xFFC9E0E7),
    border = Color(0xFF9DC1CC),
    textPrimary = Color(0xFF0B2E3A),
    textSecondary = Color(0xFF2E5564),
    textTertiary = Color(0xFF41636F),
    accent = Color(0xFFA3155F),
    onAccent = Color(0xFFFFFFFF),
    selected = Color(0xFF0B3A4A),
    onSelected = Color(0xFFFFFFFF),
    accentText = Color(0xFFA3155F),
    success = Color(0xFF1E6B52),
    destructive = Color(0xFFB3261E),
    onDestructive = Color(0xFFFFFFFF),
    warning = Color(0xFFA3155F),
    cardSurface = Color(0xFFFFFFFF),
    textOnCardPrimary = Color(0xFF0B2E3A),
    textOnCardSecondary = Color(0xFF2E5564),
    textOnCardTertiary = Color(0xFF41636F),
    borderOnCard = Color(0xFFB9D5DD),
    accentOnCard = Color(0xFFA3155F),
    successOnCard = Color(0xFF1E6B52),
    destructiveOnCard = Color(0xFFB3261E),
    warningOnCard = Color(0xFFA3155F),
    rail = Color(0xFF0B3A4A),
    railText = Color(0xFFCFE6EC),
    railTitle = Color(0xFFFFFFFF),
    railSelected = Color(0xFFE3F1F5),
    onRailSelected = Color(0xFF0B3A4A),
    balanceAbove = Color(0xFF6FC1D6),
    balanceBelow = Color(0xFFE9A8CB),
    balanceLine = Color(0xFF0B3A4A),
    tagColors = listOf(
        Color(0xFF1F7A8C), // Sea
        Color(0xFF66751F), // Kelp
        Color(0xFF9A6200), // Sand
        Color(0xFF6C4AB0), // Dusk
        Color(0xFFAD4A2C), // Buoy
        Color(0xFF2E7D4F), // Channel green
        Color(0xFF3A62A8), // Deep water
        Color(0xFF75505F), // Mussel
    ),
    onTag = Color(0xFFFFFFFF),
)

private val TideDark = TimewColors(
    isDark = true,
    bgPrimary = Color(0xFF08222B),
    bgSecondary = Color(0xFF174150),
    bgTertiary = Color(0xFF1B4654),
    border = Color(0xFF3B6D7D),
    textPrimary = Color(0xFFE3F1F5),
    textSecondary = Color(0xFFA8CBD6),
    textTertiary = Color(0xFF8DB5C2),
    accent = Color(0xFFF58AC0),
    onAccent = Color(0xFF2B0418),
    selected = Color(0xFFE3F1F5),
    onSelected = Color(0xFF08222B),
    accentText = Color(0xFFF58AC0),
    success = Color(0xFF6FD3A8),
    destructive = Color(0xFFFF9C92),
    onDestructive = Color(0xFF3A0500),
    warning = Color(0xFFF58AC0),
    cardSurface = Color(0xFF103440),
    textOnCardPrimary = Color(0xFFE3F1F5),
    textOnCardSecondary = Color(0xFFA8CBD6),
    textOnCardTertiary = Color(0xFF8DB5C2),
    borderOnCard = Color(0xFF2F6070),
    accentOnCard = Color(0xFFF58AC0),
    successOnCard = Color(0xFF6FD3A8),
    destructiveOnCard = Color(0xFFFF9C92),
    warningOnCard = Color(0xFFF58AC0),
    rail = Color(0xFF051820),
    railText = Color(0xFFA8CBD6),
    railTitle = Color(0xFFE3F1F5),
    railSelected = Color(0xFF38717F),
    onRailSelected = Color(0xFFE3F1F5),
    balanceAbove = Color(0xFF2F8FA8),
    balanceBelow = Color(0xFF9C3F74),
    balanceLine = Color(0xFFE3F1F5),
    tagColors = listOf(
        Color(0xFF5FB8CB),
        Color(0xFFB3C45A),
        Color(0xFFE0A94A),
        Color(0xFFB49AEC),
        Color(0xFFEB937A),
        Color(0xFF74C695),
        Color(0xFF8FB0EC),
        Color(0xFFD0A3B5),
    ),
    onTag = Color(0xFF051820),
)

// ---- African Savanna: dry grass, bark, burnt orange and acacia green ----

private val SavannaLight = TimewColors(
    isDark = false,
    bgPrimary = Color(0xFFF4EBDD),
    bgSecondary = Color(0xFFFCF8F2),
    bgTertiary = Color(0xFFE5D5BF),
    border = Color(0xFFC9B197),
    textPrimary = Color(0xFF33241B),
    textSecondary = Color(0xFF604C3F),
    textTertiary = Color(0xFF6B584A),
    accent = Color(0xFFAA4C0F),
    onAccent = Color(0xFFFFFFFF),
    selected = Color(0xFF462D21),
    onSelected = Color(0xFFFFFFFF),
    accentText = Color(0xFF99440D),
    success = Color(0xFF326A40),
    destructive = Color(0xFFAA172A),
    onDestructive = Color(0xFFFFFFFF),
    warning = Color(0xFF99440D),
    cardSurface = Color(0xFFFFFDFA),
    textOnCardPrimary = Color(0xFF33241B),
    textOnCardSecondary = Color(0xFF604C3F),
    textOnCardTertiary = Color(0xFF6B584A),
    borderOnCard = Color(0xFFDACBB9),
    accentOnCard = Color(0xFF99440D),
    successOnCard = Color(0xFF326A40),
    destructiveOnCard = Color(0xFFAA172A),
    warningOnCard = Color(0xFF99440D),
    rail = Color(0xFF462D21),
    railText = Color(0xFFE8DED0),
    railTitle = Color(0xFFFFFFFF),
    railSelected = Color(0xFFF4EBDD),
    onRailSelected = Color(0xFF462D21),
    balanceAbove = Color(0xFFA6BD81),
    balanceBelow = Color(0xFFDD988E),
    balanceLine = Color(0xFF462D21),
    tagColors = listOf(
        Color(0xFFB75141), // Rust
        Color(0xFF2C7D43), // Acacia
        Color(0xFF895F00), // Amber
        Color(0xFF633571), // Jacaranda
        Color(0xFF19706F), // Teal
        Color(0xFF892A54), // Berry
        Color(0xFF3D558E), // Dusk blue
        Color(0xFF7B3A08), // Sienna
    ),
    onTag = Color(0xFFFFFFFF),
)

private val SavannaDark = TimewColors(
    isDark = true,
    bgPrimary = Color(0xFF201813),
    bgSecondary = Color(0xFF413429),
    bgTertiary = Color(0xFF4A3A2F),
    border = Color(0xFF725D4C),
    textPrimary = Color(0xFFEFE7DB),
    textSecondary = Color(0xFFCCBCAB),
    textTertiary = Color(0xFFBAA794),
    accent = Color(0xFFEB904C),
    onAccent = Color(0xFF1C0D06),
    selected = Color(0xFFEFE7DB),
    onSelected = Color(0xFF201813),
    accentText = Color(0xFFF19C5A),
    success = Color(0xFF8BCD99),
    destructive = Color(0xFFF99091),
    onDestructive = Color(0xFF260908),
    warning = Color(0xFFF19C5A),
    cardSurface = Color(0xFF32271F),
    textOnCardPrimary = Color(0xFFEFE7DB),
    textOnCardSecondary = Color(0xFFCCBCAB),
    textOnCardTertiary = Color(0xFFBAA794),
    borderOnCard = Color(0xFF5F4D3E),
    accentOnCard = Color(0xFFF19C5A),
    successOnCard = Color(0xFF8BCD99),
    destructiveOnCard = Color(0xFFF99091),
    warningOnCard = Color(0xFFF19C5A),
    rail = Color(0xFF16100C),
    railText = Color(0xFFCCBCAB),
    railTitle = Color(0xFFEFE7DB),
    railSelected = Color(0xFF7D604A),
    onRailSelected = Color(0xFFEFE7DB),
    balanceAbove = Color(0xFF6A834B),
    balanceBelow = Color(0xFFA44E45),
    balanceLine = Color(0xFFEFE7DB),
    tagColors = listOf(
        Color(0xFFD57361), // Rust
        Color(0xFF6EB685), // Acacia
        Color(0xFFC49A46), // Amber
        Color(0xFFCF9BE6), // Jacaranda
        Color(0xFF81CCC7), // Teal
        Color(0xFFD991B0), // Berry
        Color(0xFF89A1DF), // Dusk blue
        Color(0xFFFEB58E), // Sienna
    ),
    onTag = Color(0xFF16100C),
)

/** A theme the user can pick in Settings. [id] is stored in the preferences, so never change it. */
enum class AppTheme(
    val id: String,
    val label: String,
    val light: TimewColors,
    val dark: TimewColors,
    /** Whether the dashboard shows the drawn savanna landscape. */
    val hasBanner: Boolean,
) {
    TIDE("tide", "Tide", TideLight, TideDark, hasBanner = false),
    SAVANNA("savanna", "African Savanna", SavannaLight, SavannaDark, hasBanner = true);

    fun colors(dark: Boolean): TimewColors = if (dark) this.dark else light

    companion object {
        val DEFAULT = TIDE

        fun fromId(id: String?): AppTheme = entries.find { it.id == id } ?: DEFAULT
    }
}

/** Material3 roles for the stock components (dialogs, menus, switches), derived from the theme's own tokens. */
internal fun TimewColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = bgTertiary,
        onPrimaryContainer = textPrimary,
        secondary = textSecondary,
        onSecondary = bgPrimary,
        secondaryContainer = bgTertiary,
        onSecondaryContainer = textPrimary,
        tertiary = success,
        onTertiary = bgPrimary,
        tertiaryContainer = bgTertiary,
        onTertiaryContainer = textPrimary,
        error = destructive,
        onError = onDestructive,
        errorContainer = destructive,
        onErrorContainer = onDestructive,
        background = bgPrimary,
        onBackground = textPrimary,
        surface = bgPrimary,
        onSurface = textPrimary,
        surfaceVariant = bgTertiary,
        onSurfaceVariant = textSecondary,
        surfaceTint = bgPrimary,
        surfaceContainerLowest = bgPrimary,
        surfaceContainerLow = bgPrimary,
        surfaceContainer = bgSecondary,
        surfaceContainerHigh = bgSecondary,
        surfaceContainerHighest = bgTertiary,
        inverseSurface = textPrimary,
        inverseOnSurface = bgPrimary,
        inversePrimary = if (isDark) accent else bgTertiary,
        outline = border,
        outlineVariant = border,
    )
}
