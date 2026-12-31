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
    TimewCard(title = "absence.io") {
        SettingSwitch(
            title = "Import absences",
            description = "Adds your approved absences from absence.io to the days off, now and each time the app starts." +
                if (appState.overtimeEnabled) "" else " They only matter while overtime tracking is on.",
            checked = appState.absenceIoEnabled,
            onCheckedChange = appState::updateAbsenceIoEnabled
        )
        if (!appState.absenceIoEnabled) return@TimewCard

        var test by remember { mutableStateOf<ConnectionTest?>(null) }
        val hasKeys = appState.absenceIoKeyId.isNotBlank() && appState.absenceIoKeySecret.isNotBlank()

        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyFields(appState, onChange = { test = null })
            SettingRow("Sync") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimewButton("Sync now", onClick = { overtimeViewModel.syncAbsences() }, enabled = hasKeys)
                    TimewButton(
                        text = "Test connection",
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
    var keyId by remember { mutableStateOf(appState.absenceIoKeyId) }
    var secret by remember { mutableStateOf(appState.absenceIoKeySecret) }
    var showSecret by remember { mutableStateOf(false) }
    SettingRow("Key ID") {
        CompactField(
            value = keyId,
            onValueChange = {
                keyId = it
                appState.updateAbsenceIoKeyId(it.trim())
                onChange()
            },
            label = "absence.io key ID",
            modifier = Modifier.fillMaxWidth()
        )
    }
    SettingRow("Key secret") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = secret,
                onValueChange = {
                    secret = it
                    appState.updateAbsenceIoKeySecret(it.trim())
                    onChange()
                },
                label = "absence.io key secret",
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                isSecret = true,
                modifier = Modifier.weight(1f)
            )
            TimewButton(if (showSecret) "Hide secret" else "Show secret", onClick = { showSecret = !showSecret })
        }
    }
}

/** Always at least one line, so that a sync doesn't move the page. */
@Composable
private fun SyncStatus(appState: AppState, overtimeViewModel: OvertimeViewModel, hasKeys: Boolean, modifier: Modifier = Modifier) {
    val lastSync = formatLastSync(appState.absenceIoLastSync)
    val imported = appState.excludedDateRanges.count { it.source == ExclusionSource.ABSENCE_IO }
    val error = overtimeViewModel.syncError
    Column(modifier.heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        if (error != null && !overtimeViewModel.isSyncing) SettingError(LocalTexts.current.settings.syncFailed(error.say(LocalTexts.current)))
        SettingHint(
            when {
                overtimeViewModel.isSyncing -> "Syncing\u2026"
                !hasKeys -> "Enter the key ID and the secret to sync."
                lastSync == null -> "Not synced yet."
                else -> "Last synced $lastSync. ${if (imported == 1) "1 absence" else "$imported absences"} in the days off."
            }
        )
    }
}

@Composable
private fun TestStatus(test: ConnectionTest?) {
    when (test) {
        null -> {}
        ConnectionTest.Running -> SettingHint("Testing the connection\u2026")
        ConnectionTest.Passed -> Text(
            text = "The connection works.",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.successOnCard,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        is ConnectionTest.Failed -> SettingError(LocalTexts.current.settings.testFailed(test.reason.say(LocalTexts.current)))
    }
}
