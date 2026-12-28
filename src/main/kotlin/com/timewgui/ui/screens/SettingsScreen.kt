package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TagSelector
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.IdleViewModel
import com.timewgui.viewmodel.LaunchAtLoginViewModel
import com.timewgui.viewmodel.OvertimeViewModel
import com.timewgui.viewmodel.TagViewModel

/** All settings on one page: the look, then the working time, then the app itself, then defaults for tasks and reports. */
@Composable
fun SettingsScreen(
    appState: AppState,
    tagViewModel: TagViewModel,
    overtimeViewModel: OvertimeViewModel,
    idleViewModel: IdleViewModel,
    launchAtLoginViewModel: LaunchAtLoginViewModel,
    modifier: Modifier = Modifier
) {
    // The user may have changed it outside the app
    LaunchedEffect(Unit) { launchAtLoginViewModel.refresh() }

    Box(modifier.fillMaxSize().background(LocalTimewColors.current.bgPrimary).verticalScroll(rememberScrollState())) {
        Column(
            // Wider, a switch would stand too far from its name
            modifier = Modifier.widthIn(max = 1000.dp).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(TimewDimensions.sectionGap)
        ) {
            ScreenHeader("Settings")
            AppearanceCard(appState)
            WorkingTimeCard(appState, overtimeViewModel)
            OvertimeCard(appState, overtimeViewModel)
            if (appState.overtimeEnabled) DaysOffCard(appState, overtimeViewModel)
            AbsenceIoCard(appState, overtimeViewModel)
            AppBehaviorCard(appState, idleViewModel, launchAtLoginViewModel)
            AiAccessCard(appState)
            TaskDefaultsCard(appState, tagViewModel)
            ReportFolderCard(appState)
        }
    }
}

@Composable
private fun AppBehaviorCard(appState: AppState, idleViewModel: IdleViewModel, launchAtLoginViewModel: LaunchAtLoginViewModel) {
    TimewCard(title = "App behavior") {
        SettingSwitch(
            title = "Detect when you\u2019re away",
            description = if (idleViewModel.isAvailable) {
                "Shows a dialog when no input is detected while the timer is running"
            } else {
                "Idle detection isn\u2019t available on this desktop. On Linux it needs X11 with the libXss library, or GNOME."
            },
            checked = appState.idleDetectionEnabled && idleViewModel.isAvailable,
            onCheckedChange = appState::updateIdleDetectionEnabled,
            enabled = idleViewModel.isAvailable
        )
        if (appState.idleDetectionEnabled && idleViewModel.isAvailable) {
            SettingRow("Away after", Modifier.padding(top = 12.dp)) {
                SavedField(
                    value = appState.idleThresholdMinutes,
                    format = Int::toString,
                    parse = ::parseIdleMinutes,
                    onSave = appState::updateIdleThresholdMinutes,
                    label = "Away after, in minutes",
                    width = 72.dp,
                    textStyle = TimewTypography.monospace
                ) { SettingHint("minutes without input") }
            }
        }
        SettingSwitch(
            title = "Start automatically",
            description = if (launchAtLoginViewModel.canEnable) {
                "Open TimewGUI when you log in"
            } else {
                "Only an installed TimewGUI can start at login. This copy runs from Gradle or a JAR file."
            },
            checked = launchAtLoginViewModel.isEnabled,
            onCheckedChange = launchAtLoginViewModel::updateEnabled,
            // An entry made by an installed copy can still be removed
            enabled = launchAtLoginViewModel.canEnable || launchAtLoginViewModel.isEnabled,
            modifier = Modifier.padding(top = 20.dp)
        )
    }
}

@Composable
private fun TaskDefaultsCard(appState: AppState, tagViewModel: TagViewModel) {
    TimewCard(title = "Default context tags") {
        SettingHint("Tags automatically added to new tasks, such as \u201Cwork\u201D", Modifier.padding(bottom = 12.dp))
        TagSelector(
            selectedTags = appState.defaultContextTags,
            availableTags = tagViewModel.activeTags,
            onTagAdded = { tag ->
                if (tag !in appState.defaultContextTags) appState.updateDefaultContextTags(appState.defaultContextTags + tag)
            },
            onTagRemoved = { tag -> appState.updateDefaultContextTags(appState.defaultContextTags - tag) }
        )
    }
}

@Composable
private fun ReportFolderCard(appState: AppState) {
    TimewCard(title = "PDF reports") {
        SettingRow("Folder") {
            SavedField(
                value = appState.pdfReportDir,
                format = { it },
                parse = ::parseReportFolder,
                onSave = appState::updatePdfReportDir,
                label = "Folder for PDF reports",
                width = null,
                placeholder = "Your home directory"
            )
            val folder = remember(appState.pdfReportDir) { resolveReportDir(appState.pdfReportDir) }
            val exists = remember(folder) { folder.isDirectory }
            SettingHint(
                text = "Reports are saved in $folder" + if (exists) "." else ", which is created with the first report.",
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
