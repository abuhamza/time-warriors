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
    railSelected = Color(0xFF1B4654),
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

// ---- African Savanna: warm earth tones ----

private val SavannaLight = TimewColors(
    isDark = false,
    bgPrimary = Color(0xFFFFF8ED),
    bgSecondary = Color(0xFFF0E0CC),
    bgTertiary = Color(0xFFE8D2B8),
    border = Color(0xFFD4B896),
    textPrimary = Color(0xFF2D1B0E),
    textSecondary = Color(0xFF6B4A30),
    textTertiary = Color(0xFF6F5035),
    accent = Color(0xFFD4760A),
    onAccent = Color(0xFF2D1B0E),
    selected = Color(0xFF5A3820),
    onSelected = Color(0xFFFFF8ED),
    accentText = Color(0xFF8F4A00),
    success = Color(0xFF3A7224),
    destructive = Color(0xFFAD3527),
    onDestructive = Color(0xFFFFFFFF),
    warning = Color(0xFF6E5000),
    cardSurface = Color(0xFFFFFFFF),
    textOnCardPrimary = Color(0xFF2D1B0E),
    textOnCardSecondary = Color(0xFF6B4A30),
    textOnCardTertiary = Color(0xFF7A5A3C),
    borderOnCard = Color(0xFFD4B896),
    accentOnCard = Color(0xFF8F4A00),
    successOnCard = Color(0xFF3A7224),
    destructiveOnCard = Color(0xFFAD3527),
    warningOnCard = Color(0xFF6E5000),
    rail = Color(0xFFF0E0CC),
    railText = Color(0xFF6B4A30),
    railTitle = Color(0xFF2D1B0E),
    railSelected = Color(0xFF5A3820),
    onRailSelected = Color(0xFFFFF8ED),
    balanceAbove = Color(0xFFE8952A),
    balanceBelow = Color(0xFFD98A7A),
    balanceLine = Color(0xFF2D1B0E),
    tagColors = listOf(
        Color(0xFFB83A2A), // Rust red
        Color(0xFF4A7C2F), // Forest green
        Color(0xFF946A00), // Deep amber
        Color(0xFF7A4A6A), // Mauve
        Color(0xFF2A7A6A), // Teal
        Color(0xFF8A2A5A), // Berry
        Color(0xFF6B6B20), // Olive
        Color(0xFFB4581F), // Burnt sienna
    ),
    onTag = Color(0xFFFFFFFF),
)

private val SavannaDark = TimewColors(
    isDark = true,
    bgPrimary = Color(0xFF2D1B0E),
    bgSecondary = Color(0xFF1A0F08),
    bgTertiary = Color(0xFF533B28),
    border = Color(0xFF7A583C),
    textPrimary = Color(0xFFF5E6D0),
    textSecondary = Color(0xFFDDBB97),
    textTertiary = Color(0xFFD0AB87),
    accent = Color(0xFFD4760A),
    onAccent = Color(0xFF1A0F08),
    selected = Color(0xFFF5E6D0),
    onSelected = Color(0xFF2D1B0E),
    accentText = Color(0xFFF0A050),
    success = Color(0xFF8ABF6E),
    destructive = Color(0xFFE58E7F),
    onDestructive = Color(0xFF1A0F08),
    warning = Color(0xFFD4A62B),
    cardSurface = Color(0xFF3B2717),
    textOnCardPrimary = Color(0xFFF5E6D0),
    textOnCardSecondary = Color(0xFFDDBB97),
    textOnCardTertiary = Color(0xFFD0AB87),
    borderOnCard = Color(0xFF624630),
    accentOnCard = Color(0xFFF0A050),
    successOnCard = Color(0xFF9CCB82),
    destructiveOnCard = Color(0xFFF0A092),
    warningOnCard = Color(0xFFE0B545),
    rail = Color(0xFF1A0F08),
    railText = Color(0xFFC4956A),
    railTitle = Color(0xFFF5E6D0),
    railSelected = Color(0xFF533B28),
    onRailSelected = Color(0xFFF5E6D0),
    balanceAbove = Color(0xFFD4760A),
    balanceBelow = Color(0xFFB0503F),
    balanceLine = Color(0xFFF5E6D0),
    tagColors = listOf(
        Color(0xFFE88B76), Color(0xFF95C077), Color(0xFFDDB04A), Color(0xFFC79BC0),
        Color(0xFF7FBDB4), Color(0xFFE59A4F), Color(0xFFA9AEDB), Color(0xFFC9AE8C),
    ),
    onTag = Color(0xFF1A0F08),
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
