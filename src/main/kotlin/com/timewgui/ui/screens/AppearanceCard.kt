package com.timewgui.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.innerFocusRing
import com.timewgui.ui.theme.AppTheme
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.viewmodel.AppState

private val Swatch = RoundedCornerShape(TimewDimensions.borderRadiusCard)

/** Theme, brightness, and what belongs to the picked theme. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceCard(appState: AppState, modifier: Modifier = Modifier) {
    val texts = LocalTexts.current
    val isDark = LocalTimewColors.current.isDark
    TimewCard(modifier = modifier, title = texts.settings.appearance) {
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppTheme.entries.forEach { theme ->
                ThemeOption(theme, theme.colors(isDark), selected = appState.theme == theme) { appState.updateTheme(theme) }
            }
        }
        SegmentedChoice(
            options = listOf(null, false, true),
            selected = appState.isDarkTheme,
            onSelect = appState::updateDarkTheme,
            label = { dark -> if (dark == null) texts.settings.system else if (dark) texts.settings.dark else texts.settings.light },
            modifier = Modifier.padding(top = 16.dp)
        )
        if (appState.isDarkTheme == null && appState.systemIsDark == null) {
            SettingHint(texts.settings.systemUnknown, Modifier.padding(top = 4.dp))
        }
        if (appState.theme.hasBanner) {
            SettingSwitch(
                title = texts.settings.landscape,
                description = texts.settings.landscapeHint,
                checked = appState.landscapeFollowsClock,
                onCheckedChange = appState::updateLandscapeFollowsClock,
                modifier = Modifier.padding(top = 16.dp)
            )
        }
    }
}

/** A theme's name under a small picture of the app in its colors. */
@Composable
private fun ThemeOption(theme: AppTheme, preview: TimewColors, selected: Boolean, onSelect: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Column(
        modifier = Modifier
            .width(184.dp)
            .clip(Swatch)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) colors.selected else colors.borderOnCard,
                shape = Swatch
            )
            // Apart from the frame of the current theme
            .then(if (focused) Modifier.innerFocusRing(colors.textOnCardPrimary) else Modifier)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onSelect
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(4.dp)).background(preview.bgPrimary)) {
            Box(Modifier.width(26.dp).fillMaxHeight().background(preview.rail))
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(44.dp).height(10.dp).background(preview.accent))
                Row(Modifier.fillMaxWidth().height(14.dp)) {
                    preview.tagColors.take(4).forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
                }
                Box(Modifier.fillMaxWidth().height(16.dp).background(preview.cardSurface))
            }
        }
        Text(
            text = if (selected) texts.settings.currentTheme(theme.label) else theme.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.selected else colors.textOnCardPrimary
        )
    }
}
