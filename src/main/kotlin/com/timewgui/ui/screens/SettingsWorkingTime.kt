package com.timewgui.ui.screens

import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.ExcludedDateRange
import com.timewgui.domain.model.ExclusionSource
import com.timewgui.domain.model.dayOff
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.DatePickerButton
import com.timewgui.ui.components.DayToggle
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.components.TimewDialog
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.OvertimeViewModel
import kotlin.time.Clock
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

private val DateFieldWidth = 196.dp

@Composable
internal fun WorkingTimeCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    val texts = LocalTexts.current
    TimewCard(title = texts.settings.workingTime) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingRow(texts.settings.dailyTarget) {
                HoursField(
                    value = appState.dailyTargetHours,
                    max = 24,
                    label = texts.settings.dailyTargetName,
                    unit = texts.settings.dailyTargetUnit,
                    onSave = {
                        appState.updateDailyTargetHours(it)
                        overtimeViewModel.refresh()
                    }
                )
            }
            SettingRow(texts.settings.weeklyTarget) {
                HoursField(
                    value = appState.weeklyTargetHours,
                    max = 168,
                    label = texts.settings.weeklyTargetName,
                    unit = texts.settings.weeklyTargetUnit,
                    onSave = appState::updateWeeklyTargetHours
                )
            }
        }
    }
}

@Composable
private fun HoursField(value: Double, max: Int, label: String, unit: String, onSave: (Double) -> Unit) {
    val texts = LocalTexts.current
    SavedField(
        value = value,
        format = { formatHoursInput(it, texts) },
        parse = { parseHours(it, max) },
        onSave = onSave,
        label = label,
        width = 72.dp,
        textStyle = TimewTypography.monospace
    ) { SettingHint(unit) }
}

@Composable
internal fun OvertimeCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    val texts = LocalTexts.current
    val switchFocus = remember { FocusRequester() }
    val startDateFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (appState.settingUpOvertime) switchFocus.requestSoon() }
    TimewCard(title = texts.settings.overtime) {
        SettingSwitch(
            title = texts.settings.overtimeTracking,
            description = texts.settings.overtimeHint,
            checked = appState.overtimeEnabled,
            modifier = Modifier.focusRequester(switchFocus),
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
                MissingStartDate(onUseToday = {
                    saveStart(today)
                    scope.launch { startDateFocus.requestSoon() }
                }, modifier = Modifier.padding(top = 16.dp))
            }
            SettingRow(texts.settings.startDate, Modifier.padding(top = 16.dp)) {
                SavedField(
                    value = appState.overtimeStartDate,
                    format = { formatDayInput(it, texts) },
                    parse = { parseStartDate(it, texts, today) },
                    onSave = { saveStart(it) },
                    label = texts.settings.startDateName,
                    width = DateFieldWidth,
                    fieldModifier = Modifier.focusRequester(startDateFocus)
                ) { set -> DatePickerButton(texts.settings.pickStartDate, appState.overtimeStartDate, onPick = set, latest = today) }
            }
            SettingRow(texts.settings.workdays, Modifier.padding(top = 8.dp)) {
                WorkdayPicker(
                    workdays = appState.workdays,
                    onChange = {
                        appState.updateWorkdays(it)
                        overtimeViewModel.refresh()
                    }
                )
                if (appState.workdays.isEmpty()) {
                    SettingHint(texts.settings.noWorkdays, Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissingStartDate(onUseToday: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(TimewIcons.Warning, contentDescription = texts.settings.warning, tint = colors.warningOnCard, modifier = Modifier.size(18.dp))
            Text(
                text = texts.settings.startDateMissing,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textOnCardPrimary
            )
        }
        TimewButton(texts.settings.startToday, onClick = onUseToday)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkdayPicker(workdays: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            DayToggle(day, day in workdays) { checked -> onChange(if (checked) workdays + day else workdays - day) }
        }
    }
}

@Composable
internal fun DaysOffCard(appState: AppState, overtimeViewModel: OvertimeViewModel) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val ranges = remember(appState.excludedDateRanges) { appState.excludedDateRanges.sortedByDescending { it.start } }
    var removing by remember { mutableStateOf<ExcludedDateRange?>(null) }
    var added by remember { mutableStateOf<ExcludedDateRange?>(null) }
    // Takes the focus when the row or button that was used is gone or disabled
    val formFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    TimewCard(title = texts.settings.daysOff) {
        SettingHint(texts.settings.daysOffHint)
        // Above the list, which may become long
        DaysOffForm(ranges, formFocus, added?.let { texts.settings.daysOffAdded(formatDays(it, texts)) }) { range ->
            appState.addExcludedDateRange(range)
            overtimeViewModel.refresh()
            added = range
            formFocus.requestFocus()
        }
        Column(
            Modifier.padding(top = 16.dp).semantics { collectionInfo = CollectionInfo(rowCount = ranges.size, columnCount = 1) }
        ) {
            if (ranges.isEmpty()) {
                Text(texts.settings.noDaysOff, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardPrimary)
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
            title = texts.settings.removeTitle,
            confirmText = texts.settings.remove,
            confirmKind = ButtonKind.DESTRUCTIVE,
            onConfirm = {
                appState.removeExcludedDateRange(range)
                overtimeViewModel.refresh()
                removing = null
                added = null
                scope.launch { formFocus.requestSoon() }
            },
            onDismiss = { removing = null }
        ) {
            Text(
                text = listOfNotNull(formatDays(range, texts), range.shownReason(texts)).joinToString(", "),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = texts.settings.removeHint,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            if (range.source == ExclusionSource.ABSENCE_IO && appState.absenceIoEnabled) {
                Text(
                    text = texts.settings.removeSynced,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/** Null if the user gave none. */
private fun ExcludedDateRange.shownReason(texts: Texts): String? = dayOff.takeIf { it.label != null || it.isAbsence }?.name(texts)

@Composable
private fun DaysOffRow(range: ExcludedDateRange, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val days = formatDays(range, texts)
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = TimewDimensions.controlHeight),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(days, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardPrimary, modifier = Modifier.width(220.dp))
        Text(
            text = range.shownReason(texts).orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textOnCardPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (range.source == ExclusionSource.ABSENCE_IO) SettingHint(texts.settings.fromAbsenceIo)
        TimewIconButton(TimewIcons.Close, texts.settings.removeDays(days), onClick = onRemove, tint = colors.textOnCardSecondary)
    }
}

/** Adds days off. The texts stay when something is wrong with them. */
@Composable
private fun DaysOffForm(
    existing: List<ExcludedDateRange>,
    focus: FocusRequester,
    /** What was just added. The list may be out of view, so it is said at the field that gets the focus. */
    added: String?,
    onAdd: (ExcludedDateRange) -> Unit
) {
    val texts = LocalTexts.current
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf<DaysOffForm?>(null) }
    // Another language may read a day that this one refused
    LaunchedEffect(texts) { if (errors != null) errors = parseDaysOff(first, last, label, existing, texts).takeIf { it.range == null } }

    fun add() {
        val form = parseDaysOff(first, last, label, existing, texts)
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
        SettingRow(texts.settings.firstDay) {
            DayInput(first, { first = it; errors = null }, texts.settings.firstDayName, texts.settings.pickFirstDay, texts.settings.firstDayExample, errors?.firstError, onEnter = { add() }, modifier = Modifier.focusRequester(focus), done = added.takeIf { first.isEmpty() }, onRewrite = { first = it })
        }
        SettingRow(texts.settings.lastDay) {
            DayInput(last, { last = it; errors = null }, texts.settings.lastDayName, texts.settings.pickLastDay, texts.settings.sameDay, errors?.lastError, onEnter = { add() }, onRewrite = { last = it })
        }
        SettingRow(texts.settings.reason) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactField(
                    value = label,
                    onValueChange = { label = it },
                    label = texts.settings.reasonName,
                    placeholder = texts.settings.reasonExample,
                    onEnter = { add() },
                    modifier = Modifier.weight(1f)
                )
                TimewButton(texts.settings.addDaysOff, onClick = { add() }, enabled = first.isNotBlank())
            }
        }
    }
}

@Composable
private fun DayInput(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    /** Name of the button that opens the calendar. */
    pickLabel: String,
    placeholder: String,
    error: Phrase?,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
    /** What was done with the last text. */
    done: String? = null,
    /** Gets the same day in the usual form, or as a newly chosen language writes it. */
    onRewrite: (String) -> Unit = onChange
) {
    val texts = LocalTexts.current
    // Only complains once the user has left the field
    var leaveError by remember { mutableStateOf<Phrase?>(null) }
    val shownError = (error ?: leaveError)?.say(texts)
    val parsed = parseDay(text, texts) as? Parsed.Valid
    var writtenIn by remember { mutableStateOf(texts) }
    LaunchedEffect(texts) {
        val rewritten = rewriteDay(text, writtenIn, texts)
        if (rewritten != text) onRewrite(rewritten)
        if (parseDay(rewritten, texts) is Parsed.Valid) leaveError = null
        writtenIn = texts
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CompactField(
            value = text,
            onValueChange = { leaveError = null; onChange(it) },
            label = listOfNotNull(label, done).joinToString(". "),
            placeholder = placeholder,
            error = shownError,
            onLeave = {
                when (val day = parseDay(text, texts)) {
                    is Parsed.Valid -> if (text != formatDayInput(day.value, texts)) onRewrite(formatDayInput(day.value, texts))
                    is Parsed.Invalid -> if (text.isNotBlank()) leaveError = day.reason
                }
            },
            onEnter = onEnter,
            modifier = modifier.width(DateFieldWidth)
        )
        DatePickerButton(pickLabel, parsed?.value, onPick = { leaveError = null; onChange(formatDayInput(it, texts)) })
    }
    if (shownError != null) SettingError(shownError, Modifier.padding(top = 4.dp))
    else if (done != null) SettingHint(done, Modifier.padding(top = 4.dp))
}
