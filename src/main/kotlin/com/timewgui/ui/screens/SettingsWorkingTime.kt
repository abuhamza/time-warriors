package com.timewgui.ui.screens

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.DatePickerButton
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.TimewDialog
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.shortName
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.OvertimeViewModel
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

private val DateFieldWidth = 168.dp

@Composable
internal fun WorkingTimeCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    TimewCard(title = "Working time") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingRow("Daily target") {
                HoursField(
                    value = appState.dailyTargetHours,
                    max = 24,
                    label = "Daily target, in hours",
                    unit = "hours on each workday",
                    onSave = {
                        appState.updateDailyTargetHours(it)
                        overtimeViewModel.refresh()
                    }
                )
            }
            SettingRow("Weekly target") {
                HoursField(
                    value = appState.weeklyTargetHours,
                    max = 168,
                    label = "Weekly target, in hours",
                    unit = "hours a week, used in reports",
                    onSave = appState::updateWeeklyTargetHours
                )
            }
        }
    }
}

@Composable
private fun HoursField(value: Double, max: Int, label: String, unit: String, onSave: (Double) -> Unit) {
    SavedField(
        value = value,
        format = ::formatHoursInput,
        parse = { parseHours(it, max) },
        onSave = onSave,
        label = label,
        width = 72.dp,
        textStyle = TimewTypography.monospace
    ) { SettingHint(unit) }
}

@Composable
internal fun OvertimeCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    TimewCard(title = "Overtime") {
        SettingSwitch(
            title = "Overtime tracking",
            description = "Adds the hours beyond the daily target on workdays and all hours on other days. " +
                "Missing hours are subtracted once the day is over.",
            checked = appState.overtimeEnabled,
            onCheckedChange = {
                appState.updateOvertimeEnabled(it)
                overtimeViewModel.refresh()
            }
        )
        if (appState.overtimeEnabled) {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())

            fun saveStart(date: LocalDate) {
                appState.updateOvertimeStartDate(date)
                overtimeViewModel.refresh()
            }
            if (appState.overtimeStartDateMissing) {
                MissingStartDate(onUseToday = { saveStart(today) }, modifier = Modifier.padding(top = 16.dp))
            }
            SettingRow("Start date", Modifier.padding(top = 16.dp)) {
                SavedField(
                    value = appState.overtimeStartDate,
                    format = ::formatDayInput,
                    parse = { parseStartDate(it, today) },
                    onSave = { saveStart(it) },
                    label = "Start date of the overtime balance",
                    width = DateFieldWidth
                ) { set -> DatePickerButton("Pick start date", appState.overtimeStartDate, onPick = set, latest = today) }
            }
            SettingRow("Workdays", Modifier.padding(top = 8.dp)) {
                WorkdayPicker(
                    workdays = appState.workdays,
                    onChange = {
                        appState.updateWorkdays(it)
                        overtimeViewModel.refresh()
                    }
                )
                if (appState.workdays.isEmpty()) {
                    SettingHint("Without workdays, all tracked hours count as overtime.", Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissingStartDate(onUseToday: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Warning, contentDescription = "Warning", tint = colors.warningOnCard, modifier = Modifier.size(18.dp))
            Text(
                text = "No start date is set, so the balance starts over every day. Enter the day it should count from.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textOnCardPrimary
            )
        }
        TimewButton("Start from today", onClick = onUseToday)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkdayPicker(workdays: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            WorkdayToggle(day, day in workdays) { checked -> onChange(if (checked) workdays + day else workdays - day) }
        }
    }
}

@Composable
private fun WorkdayToggle(day: DayOfWeek, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val content = if (checked) colors.onSelected else colors.textPrimary
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(if (checked) colors.selected else colors.bgTertiary)
            .then(if (focused) Modifier.border(2.dp, colors.textPrimary, shape) else Modifier)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onValueChange = onChange
            )
            .semantics { contentDescription = day.name.lowercase().replaceFirstChar(Char::uppercase) }
            .heightIn(min = TimewDimensions.controlHeight)
            // All seven fit in a row in the smallest window
            .width(60.dp)
    ) {
        if (checked) Icon(Icons.Outlined.Check, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Text(day.shortName, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

@Composable
internal fun DaysOffCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    val colors = LocalTimewColors.current
    val ranges = remember(appState.excludedDateRanges) { appState.excludedDateRanges.sortedByDescending { it.start } }
    var removing by remember { mutableStateOf<ExcludedDateRange?>(null) }

    TimewCard(title = "Days off") {
        SettingHint("Vacation, holidays and sick days. They have no target, so nothing is missing on them.")
        // Above the list, which may become long
        DaysOffForm(ranges) { range ->
            appState.addExcludedDateRange(range)
            overtimeViewModel.refresh()
        }
        Column(
            Modifier.padding(top = 16.dp).semantics { collectionInfo = CollectionInfo(rowCount = ranges.size, columnCount = 1) }
        ) {
            if (ranges.isEmpty()) {
                Text("No days off yet.", style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardPrimary)
            }
            ranges.forEachIndexed { index, range ->
                if (index > 0) HorizontalDivider(color = colors.borderOnCard)
                DaysOffRow(
                    range = range,
                    onRemove = { removing = range },
                    modifier = Modifier.semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }
                )
            }
        }
    }

    removing?.let { range ->
        TimewDialog(
            title = "Remove day off?",
            confirmText = "Remove",
            confirmKind = ButtonKind.DESTRUCTIVE,
            onConfirm = {
                appState.removeExcludedDateRange(range)
                overtimeViewModel.refresh()
                removing = null
            },
            onDismiss = { removing = null }
        ) {
            Text(
                text = formatDays(range) + if (range.label.isBlank()) "" else ", ${range.label}",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = "Workdays in it get their target back, so hours missing on them are subtracted again.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            if (range.source == ExclusionSource.ABSENCE_IO && appState.absenceIoEnabled) {
                Text(
                    text = "It comes from absence.io, so the next sync adds it again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun DaysOffRow(range: ExcludedDateRange, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val days = formatDays(range)
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = TimewDimensions.controlHeight),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(days, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardPrimary, modifier = Modifier.width(220.dp))
        Text(
            text = range.label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textOnCardPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (range.source == ExclusionSource.ABSENCE_IO) SettingHint("from absence.io")
        TimewIconButton(Icons.Outlined.Close, "Remove $days", onClick = onRemove, tint = colors.textOnCardSecondary)
    }
}

/** Adds days off. The texts stay when something is wrong with them. */
@Composable
private fun DaysOffForm(existing: List<ExcludedDateRange>, onAdd: (ExcludedDateRange) -> Unit) {
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf<DaysOffForm?>(null) }

    fun add() {
        val form = parseDaysOff(first, last, label, existing)
        if (form.range == null) {
            errors = form
            return
        }
        onAdd(form.range)
        first = ""
        last = ""
        label = ""
        errors = null
    }

    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingRow("First day") {
            DayInput(first, { first = it; errors = null }, "First day off", "e.g. 24 Nov 2026", errors?.firstError, onEnter = { add() })
        }
        SettingRow("Last day") {
            DayInput(last, { last = it; errors = null }, "Last day off", "Same day", errors?.lastError, onEnter = { add() })
        }
        SettingRow("Reason") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactField(
                    value = label,
                    onValueChange = { label = it },
                    label = "Reason for the days off",
                    placeholder = "e.g. vacation",
                    onEnter = { add() },
                    modifier = Modifier.weight(1f)
                )
                TimewButton("Add days off", onClick = { add() }, enabled = first.isNotBlank())
            }
        }
    }
}

@Composable
private fun DayInput(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    placeholder: String,
    error: String?,
    onEnter: () -> Unit
) {
    // Only complains once the user has left the field
    var leaveError by remember { mutableStateOf<String?>(null) }
    val shownError = error ?: leaveError
    val parsed = parseDay(text) as? Parsed.Valid
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CompactField(
            value = text,
            onValueChange = { leaveError = null; onChange(it) },
            label = label,
            placeholder = placeholder,
            error = shownError,
            onLeave = {
                when (val day = parseDay(text)) {
                    is Parsed.Valid -> if (text != formatDayInput(day.value)) onChange(formatDayInput(day.value))
                    is Parsed.Invalid -> if (text.isNotBlank()) leaveError = day.reason
                }
            },
            onEnter = onEnter,
            modifier = Modifier.width(DateFieldWidth)
        )
        DatePickerButton("Pick ${label.lowercase()}", parsed?.value, onPick = { leaveError = null; onChange(formatDayInput(it)) })
    }
    if (shownError != null) SettingError(shownError, Modifier.padding(top = 4.dp))
}
