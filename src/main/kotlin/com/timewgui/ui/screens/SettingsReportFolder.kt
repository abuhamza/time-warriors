package com.timewgui.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.reasonIn
import com.timewgui.ui.components.Selectable
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.chooseFolder
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.AppState
import kotlinx.coroutines.launch
import java.nio.file.Files

/** Where exported reports go. The folder is chosen in the system's own dialog. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportFolderCard(appState: AppState) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    val chooseFocus = remember { FocusRequester() }
    val folder = remember(appState.pdfReportDir) { resolveReportDir(appState.pdfReportDir) }
    val exists = remember(folder) { folder.isDirectory }

    fun choose() {
        // The dialog doesn't always block the window
        if (choosing) return
        choosing = true
        scope.launch {
            chooseFolder(texts.settings.folderDialog, folder)
                .onSuccess { chosen ->
                    when {
                        chosen == null -> Unit
                        !Files.isWritable(chosen.toPath()) ->
                            appState.showError(Phrase { it.errors.folderNotWritable("$chosen") })
                        else -> appState.updatePdfReportDir(chosen.path)
                    }
                }
                .onFailure { appState.showError(it.reasonIn(ErrorTexts::folderNotChanged)) }
            choosing = false
        }
    }

    TimewCard(title = texts.settings.pdfReports) {
        SettingRow(texts.settings.folder) {
            // In line with the text below, despite the room for its focus frame
            Selectable(folder.path, Modifier.offset(x = (-4).dp), colors.textOnCardPrimary) {
                Text(folder.path, style = MaterialTheme.typography.bodyLarge, color = colors.textOnCardPrimary)
            }
            SettingHint(if (exists) texts.settings.savedHere else texts.settings.savedHereLater)
            FlowRow(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimewButton(texts.settings.chooseFolder, onClick = ::choose, modifier = Modifier.focusRequester(chooseFocus))
                if (appState.pdfReportDir.isNotEmpty()) {
                    TimewButton(texts.settings.defaultFolder, onClick = {
                        appState.updatePdfReportDir("")
                        // This button is gone then
                        scope.launch { chooseFocus.requestSoon() }
                    })
                }
            }
        }
    }
}
