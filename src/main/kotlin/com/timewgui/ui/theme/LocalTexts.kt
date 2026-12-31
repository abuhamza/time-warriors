package com.timewgui.ui.theme

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import com.timewgui.domain.text.Texts

/** The app's texts in the chosen language. Provided by [TimewGuiTheme]. */
val LocalTexts: ProvidableCompositionLocal<Texts> = staticCompositionLocalOf {
    error("No Texts provided. Wrap content in TimewGuiTheme.")
}
