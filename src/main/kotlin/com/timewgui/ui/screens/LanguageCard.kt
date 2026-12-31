package com.timewgui.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timewgui.domain.system.appVersion
import com.timewgui.domain.text.Language
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.Selectable
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import java.awt.Desktop
import java.net.URI
import java.net.URLEncoder

/** The globe is for those who can't read the title. */
@Composable
internal fun LanguageCard(appState: AppState) {
    val texts = LocalTexts.current
    TimewCard(title = texts.language.title, icon = TimewIcons.Globe) {
        SegmentedChoice(
            options = listOf(null) + Language.entries,
            selected = appState.chosenLanguage,
            onSelect = appState::updateLanguage,
            label = { it?.ownName ?: texts.language.system(appState.systemLanguage.ownName) }
        )
        val address = translationIssueUrl(appState.language, appVersion)
        var noBrowser by remember { mutableStateOf(false) }
        TimewButton(
            texts.language.report,
            onClick = { noBrowser = runCatching { Desktop.getDesktop().browse(URI(address)) }.isFailure },
            modifier = Modifier.padding(top = 16.dp)
        )
        if (noBrowser) {
            SettingError(texts.language.noBrowser, Modifier.padding(top = 8.dp))
            Selectable(address, color = LocalTimewColors.current.textOnCardPrimary) {
                Text(address, style = TimewTypography.monospace, color = LocalTimewColors.current.textOnCardPrimary)
            }
        }
    }
}

/** Opens a new issue on GitHub in which only the [language] and the app's [version] are filled in. */
internal fun translationIssueUrl(language: Language, version: String): String {
    // In English, as those who maintain the app read it
    val body = "Language: ${language.ownName}\nVersion: $version\n\nText in the app:\nBetter:\n"
    return "https://github.com/abuhamza/time-warriors/issues/new" +
        "?title=${encoded("Translation: ${language.ownName}")}&body=${encoded(body)}"
}

private fun encoded(text: String): String = URLEncoder.encode(text, Charsets.UTF_8).replace("+", "%20")
