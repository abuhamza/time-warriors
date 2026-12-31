package com.timewgui.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timewgui.domain.text.Texts

/** Layout and dimension constants. */
object TimewDimensions {
    val sectionGap: Dp = 16.dp
    val sidebarWidth: Dp = 200.dp
    val sidebarWidthCollapsed: Dp = 56.dp
    val borderRadiusInput: Dp = 6.dp
    val borderRadiusCard: Dp = 8.dp
    val borderRadiusControl: Dp = 6.dp
    val controlHeight: Dp = 36.dp
    val topBarHeight: Dp = 60.dp
    val bannerHeight: Dp = 96.dp
    val bannerHeightCompact: Dp = 56.dp
}

/** Main theme composable for TimewGUI: colors of the picked [theme], shared type and Material3 roles. */
@Composable
fun TimewGuiTheme(
    theme: AppTheme = AppTheme.DEFAULT,
    darkTheme: Boolean,
    texts: Texts,
    content: @Composable () -> Unit,
) {
    val timewColors = theme.colors(darkTheme)
    val colorScheme = remember(timewColors) { timewColors.toColorScheme() }

    // The content color also tints hovered and pressed controls, by default with black
    CompositionLocalProvider(
        LocalTimewColors provides timewColors,
        LocalContentColor provides timewColors.textPrimary,
        LocalTexts provides texts,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DefaultTypography,
            content = content,
        )
    }
}
