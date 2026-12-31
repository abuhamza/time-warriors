package com.timewgui.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.timewgui.domain.api.absenceErrorText
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.text.Phrase
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.OvertimeViewModel

private sealed interface ConnectionTest {
    data object Running : ConnectionTest
    data object Passed : ConnectionTest
    data class Failed(val reason: Phrase) : ConnectionTest
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AbsenceIoCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    val texts = LocalTexts.current
    TimewCard(title = "absence.io") {
        SettingSwitch(
            title = texts.settings.importAbsences,
            description = if (appState.overtimeEnabled) texts.settings.importHint else texts.settings.importHintUnused,
            checked = appState.absenceIoEnabled,
            onCheckedChange = appState::updateAbsenceIoEnabled
        )
        if (!appState.absenceIoEnabled) return@TimewCard

        var test by remember { mutableStateOf<ConnectionTest?>(null) }
        val hasKeys = appState.absenceIoKeyId.isNotBlank() && appState.absenceIoKeySecret.isNotBlank()

        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyFields(appState, onChange = { test = null })
            SettingRow(texts.settings.sync) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimewButton(texts.settings.syncNow, onClick = { overtimeViewModel.syncAbsences() }, enabled = hasKeys)
                    TimewButton(
                        text = texts.settings.testConnection,
                        onClick = {
                            // Not disabled meanwhile, as it would lose the focus
                            if (test == ConnectionTest.Running) return@TimewButton
                            test = ConnectionTest.Running
                            overtimeViewModel.testAbsenceConnection { result ->
                                test = result.fold({ ConnectionTest.Passed }, { ConnectionTest.Failed(absenceErrorText(it)) })
                            }
                        },
                        enabled = hasKeys
                    )
                }
                SyncStatus(appState, overtimeViewModel, hasKeys, Modifier.padding(top = 8.dp))
                TestStatus(test)
            }
        }
    }
}

/** Saved as they are typed, because the buttons below need them at once. */
@Composable
private fun KeyFields(appState: AppState, onChange: () -> Unit) {
    val texts = LocalTexts.current
    var keyId by remember { mutableStateOf(appState.absenceIoKeyId) }
    var secret by remember { mutableStateOf(appState.absenceIoKeySecret) }
    var showSecret by remember { mutableStateOf(false) }
    SettingRow(texts.settings.keyId) {
        CompactField(
            value = keyId,
            onValueChange = {
                keyId = it
                appState.updateAbsenceIoKeyId(it.trim())
                onChange()
            },
            label = texts.settings.keyIdName,
            modifier = Modifier.fillMaxWidth()
        )
    }
    SettingRow(texts.settings.keySecret) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = secret,
                onValueChange = {
                    secret = it
                    appState.updateAbsenceIoKeySecret(it.trim())
                    onChange()
                },
                label = texts.settings.keySecretName,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                isSecret = true,
                modifier = Modifier.weight(1f)
            )
            TimewButton(if (showSecret) texts.settings.hideSecret else texts.settings.showSecret, onClick = { showSecret = !showSecret })
        }
    }
}

/** Always at least one line, so that a sync doesn't move the page. */
@Composable
private fun SyncStatus(appState: AppState, overtimeViewModel: OvertimeViewModel, hasKeys: Boolean, modifier: Modifier = Modifier) {
    val texts = LocalTexts.current
    val lastSync = formatLastSync(appState.absenceIoLastSync, texts)
    val imported = appState.excludedDateRanges.count { it.source == ExclusionSource.ABSENCE_IO }
    val error = overtimeViewModel.syncError
    Column(modifier.heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        if (error != null && !overtimeViewModel.isSyncing) SettingError(texts.settings.syncFailed(error.say(texts)))
        SettingHint(
            when {
                overtimeViewModel.isSyncing -> texts.settings.syncing
                !hasKeys -> texts.settings.keysMissing
                lastSync == null -> texts.settings.notSynced
                else -> texts.settings.lastSynced(lastSync, imported)
            }
        )
    }
}

@Composable
private fun TestStatus(test: ConnectionTest?) {
    val texts = LocalTexts.current
    when (test) {
        null -> {}
        ConnectionTest.Running -> SettingHint(texts.settings.testing)
        ConnectionTest.Passed -> Text(
            text = texts.settings.connectionWorks,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.successOnCard,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        is ConnectionTest.Failed -> SettingError(texts.settings.testFailed(test.reason.say(texts)))
    }
}
