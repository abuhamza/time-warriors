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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TagSelector
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.theme.LocalTexts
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
            ScreenHeader(LocalTexts.current.common.settings)
            AppearanceCard(appState)
            LanguageCard(appState)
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
    val texts = LocalTexts.current
    TimewCard(title = texts.settings.behavior) {
        SettingSwitch(
            title = texts.settings.detectAway,
            description = if (idleViewModel.isAvailable) {
                texts.settings.detectAwayHint
            } else {
                texts.settings.detectAwayUnavailable
            },
            checked = appState.idleDetectionEnabled && idleViewModel.isAvailable,
            onCheckedChange = appState::updateIdleDetectionEnabled,
            enabled = idleViewModel.isAvailable
        )
        if (appState.idleDetectionEnabled && idleViewModel.isAvailable) {
            SettingRow(texts.settings.awayAfter, Modifier.padding(top = 12.dp)) {
                SavedField(
                    value = appState.idleThresholdMinutes,
                    format = Int::toString,
                    parse = ::parseIdleMinutes,
                    onSave = appState::updateIdleThresholdMinutes,
                    label = texts.settings.awayAfterName,
                    width = 72.dp,
                    textStyle = TimewTypography.monospace
                ) { SettingHint(texts.settings.awayAfterUnit) }
            }
        }
        SettingSwitch(
            title = texts.settings.startAutomatically,
            description = if (launchAtLoginViewModel.canEnable) {
                texts.settings.startAutomaticallyHint
            } else {
                texts.settings.startAutomaticallyUnavailable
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
    val texts = LocalTexts.current
    TimewCard(title = texts.settings.defaultTags) {
        SettingHint(texts.settings.defaultTagsHint, Modifier.padding(bottom = 12.dp))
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
