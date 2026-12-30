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

// ---- African Savanna: acacia green, pale dry ground, and burnt orange for what acts or needs attention ----
// Ground and sidebar keep away from the hue of the accent. In one brown family with it, nothing stands out.

private val SavannaLight = TimewColors(
    isDark = false,
    bgPrimary = Color(0xFFF5F4EF),
    bgSecondary = Color(0xFFFCFBF9),
    bgTertiary = Color(0xFFE2E0D7),
    border = Color(0xFFC1BEB2),
    textPrimary = Color(0xFF232720),
    textSecondary = Color(0xFF4A4F46),
    textTertiary = Color(0xFF595E55),
    accent = Color(0xFFAC4D15),
    onAccent = Color(0xFFFFFFFF),
    selected = Color(0xFF203C2C),
    onSelected = Color(0xFFFFFFFF),
    accentText = Color(0xFF9D4613),
    success = Color(0xFF2E6941),
    destructive = Color(0xFFAC1635),
    onDestructive = Color(0xFFFFFFFF),
    warning = Color(0xFF9D4613),
    cardSurface = Color(0xFFFFFFFF),
    textOnCardPrimary = Color(0xFF232720),
    textOnCardSecondary = Color(0xFF4A4F46),
    textOnCardTertiary = Color(0xFF595E55),
    borderOnCard = Color(0xFFD8D6CF),
    accentOnCard = Color(0xFF9D4613),
    successOnCard = Color(0xFF2E6941),
    destructiveOnCard = Color(0xFFAC1635),
    warningOnCard = Color(0xFF9D4613),
    rail = Color(0xFF203C2C),
    railText = Color(0xFFE2DED1),
    railTitle = Color(0xFFFFFFFF),
    railSelected = Color(0xFFF5F4EF),
    onRailSelected = Color(0xFF203C2C),
    balanceAbove = Color(0xFFA1CB9C),
    balanceBelow = Color(0xFFE8C494),
    balanceLine = Color(0xFF203C2C),
    tagColors = listOf(
        Color(0xFF9C4249), // Baobab flower
        Color(0xFF2B7444), // Acacia
        Color(0xFF8B640F), // Amber
        Color(0xFF72438D), // Jacaranda
        Color(0xFF147175), // Teal
        Color(0xFF7E3261), // Berry
        Color(0xFF3C5C98), // Dusk blue
        Color(0xFF6A7226), // Olive
    ),
    onTag = Color(0xFFFFFFFF),
)

private val SavannaDark = TimewColors(
    isDark = true,
    bgPrimary = Color(0xFF181A16),
    bgSecondary = Color(0xFF343831),
    bgTertiary = Color(0xFF3B3F37),
    border = Color(0xFF60655B),
    textPrimary = Color(0xFFEAE8E1),
    textSecondary = Color(0xFFC1BEB5),
    textTertiary = Color(0xFFABA89E),
    accent = Color(0xFFEDA063),
    onAccent = Color(0xFF1C0A00),
    selected = Color(0xFFEAE8E1),
    onSelected = Color(0xFF181A16),
    accentText = Color(0xFFF3AD6D),
    success = Color(0xFF8CD19E),
    destructive = Color(0xFFF9929A),
    onDestructive = Color(0xFF1E0708),
    warning = Color(0xFFF3AD6D),
    cardSurface = Color(0xFF242721),
    textOnCardPrimary = Color(0xFFEAE8E1),
    textOnCardSecondary = Color(0xFFC1BEB5),
    textOnCardTertiary = Color(0xFFABA89E),
    borderOnCard = Color(0xFF4A4F47),
    accentOnCard = Color(0xFFF3AD6D),
    successOnCard = Color(0xFF8CD19E),
    destructiveOnCard = Color(0xFFF9929A),
    warningOnCard = Color(0xFFF3AD6D),
    rail = Color(0xFF0F110D),
    railText = Color(0xFFC1BEB5),
    railTitle = Color(0xFFEAE8E1),
    railSelected = Color(0xFF506E5C),
    onRailSelected = Color(0xFFF7F5EF),
    balanceAbove = Color(0xFF557D56),
    balanceBelow = Color(0xFF734F75),
    balanceLine = Color(0xFFEAE8E1),
    tagColors = listOf(
        Color(0xFFEA8885), // Baobab flower
        Color(0xFF69C090), // Acacia
        Color(0xFFDEBE64), // Amber
        Color(0xFFD0ADF0), // Jacaranda
        Color(0xFF76C7CC), // Teal
        Color(0xFFE29AC3), // Berry
        Color(0xFF8FAEE8), // Dusk blue
        Color(0xFFACC279), // Olive
    ),
    onTag = Color(0xFF0E100C),
)

// ---- Granite: neutral grays, one blue, amber for warnings ----
// For everyone who wants no tint. Secondary and tertiary text reach 7:1, and what matters differs in blue against yellow,
// which people with red-green color blindness can tell apart. `ThemeContrastTest` checks both.

private val GraniteLight = TimewColors(
    isDark = false,
    bgPrimary = Color(0xFFF3F4F5),
    bgSecondary = Color(0xFFFBFCFC),
    bgTertiary = Color(0xFFDEE0E2),
    border = Color(0xFFB9BBBE),
    textPrimary = Color(0xFF17181B),
    textSecondary = Color(0xFF3D4044),
    textTertiary = Color(0xFF4A4D52),
    accent = Color(0xFF015AB6),
    onAccent = Color(0xFFFFFFFF),
    selected = Color(0xFF282B30),
    onSelected = Color(0xFFFFFFFF),
    accentText = Color(0xFF0152A7),
    success = Color(0xFF206137),
    destructive = Color(0xFFA50E15),
    onDestructive = Color(0xFFFFFFFF),
    warning = Color(0xFF814802),
    cardSurface = Color(0xFFFFFFFF),
    textOnCardPrimary = Color(0xFF17181B),
    textOnCardSecondary = Color(0xFF3D4044),
    textOnCardTertiary = Color(0xFF4A4D52),
    borderOnCard = Color(0xFFD3D4D7),
    accentOnCard = Color(0xFF0152A7),
    successOnCard = Color(0xFF206137),
    destructiveOnCard = Color(0xFFA50E15),
    warningOnCard = Color(0xFF814802),
    rail = Color(0xFFE5E6E8),
    railText = Color(0xFF36383C),
    railTitle = Color(0xFF17181B),
    railSelected = Color(0xFF282B30),
    onRailSelected = Color(0xFFFFFFFF),
    balanceAbove = Color(0xFF8FC1EB),
    balanceBelow = Color(0xFFEFC283),
    balanceLine = Color(0xFF282B30),
    tagColors = listOf(
        Color(0xFF4A5498), // Slate blue
        Color(0xFF2C6D3E), // Lichen
        Color(0xFF926518), // Ochre
        Color(0xFF643B9A), // Amethyst
        Color(0xFFAF3E30), // Brick
        Color(0xFF1F7074), // Verdigris
        Color(0xFF8A3362), // Garnet
        Color(0xFF4F5359), // Graphite
    ),
    onTag = Color(0xFFFFFFFF),
)

private val GraniteDark = TimewColors(
    isDark = true,
    bgPrimary = Color(0xFF161719),
    bgSecondary = Color(0xFF333437),
    bgTertiary = Color(0xFF38393C),
    border = Color(0xFF616367),
    textPrimary = Color(0xFFEFF0F1),
    textSecondary = Color(0xFFCFD1D4),
    textTertiary = Color(0xFFB5B7BB),
    accent = Color(0xFF7CB9F8),
    onAccent = Color(0xFF021020),
    selected = Color(0xFFEFF0F1),
    onSelected = Color(0xFF161719),
    accentText = Color(0xFF8CC3FC),
    success = Color(0xFF89DA9F),
    destructive = Color(0xFFFEA09D),
    onDestructive = Color(0xFF1E0708),
    warning = Color(0xFFF0BE6D),
    cardSurface = Color(0xFF222425),
    textOnCardPrimary = Color(0xFFEFF0F1),
    textOnCardSecondary = Color(0xFFCFD1D4),
    textOnCardTertiary = Color(0xFFB5B7BB),
    borderOnCard = Color(0xFF484A4E),
    accentOnCard = Color(0xFF8CC3FC),
    successOnCard = Color(0xFF89DA9F),
    destructiveOnCard = Color(0xFFFEA09D),
    warningOnCard = Color(0xFFF0BE6D),
    rail = Color(0xFF0E0E10),
    railText = Color(0xFFCFD1D4),
    railTitle = Color(0xFFEFF0F1),
    railSelected = Color(0xFF5E6268),
    onRailSelected = Color(0xFFFCFCFC),
    balanceAbove = Color(0xFF4176A6),
    balanceBelow = Color(0xFF706827),
    balanceLine = Color(0xFFEFF0F1),
    tagColors = listOf(
        Color(0xFF8A97E8), // Slate blue
        Color(0xFF86D29B), // Lichen
        Color(0xFFEAC26B), // Ochre
        Color(0xFFCBA4EE), // Amethyst
        Color(0xFFEF8C78), // Brick
        Color(0xFF81CDD1), // Verdigris
        Color(0xFFE38AB5), // Garnet
        Color(0xFFADB1B8), // Graphite
    ),
    onTag = Color(0xFF0D1014),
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
    SAVANNA("savanna", "African Savanna", SavannaLight, SavannaDark, hasBanner = true),
    GRANITE("granite", "Granite", GraniteLight, GraniteDark, hasBanner = false);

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
