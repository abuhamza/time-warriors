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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.timewgui.domain.DateEdit
import com.timewgui.domain.TaskEdit
import com.timewgui.domain.cleanContextTags
import com.timewgui.domain.model.RecurrenceEndType
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.DatePickerButton
import com.timewgui.ui.components.DayToggle
import com.timewgui.ui.components.FailureText
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.TagSelector
import com.timewgui.ui.components.TimewDialog
import com.timewgui.ui.components.fieldName
import com.timewgui.ui.components.focusRing
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.timewFieldColors
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What the task form was filled with. [status] is null for a repeating task, [rule] for one that doesn't repeat. */
internal data class TaskInput(
    val title: String,
    val contextTags: List<String>,
    val note: String,
    val status: TaskStatus?,
    val rule: RecurrenceRule?,
    val due: LocalDate? = null,
) {
    /** Only what differs from [task], so that saving keeps what another program changed since the form was opened. */
    fun changesTo(task: Task) = TaskEdit(
        title = title.takeIf { it != task.title },
        contextTags = contextTags.takeIf { it != task.contextTags },
        note = note.takeIf { it != task.note },
        status = status.takeIf { it != task.status },
        rule = rule.takeIf { it != task.recurrenceRule },
        due = DateEdit(due).takeIf { due != task.dueDate },
    )
}

/** Creates a task, or changes [task] if one is given. Stays open with the reason when [onSave] fails. */
@Composable
internal fun TaskDialog(
    task: Task?,
    defaultTags: List<String>,
    suggestedTags: List<String>,
    onSave: suspend (TaskInput) -> Result<Unit>,
    onDismiss: () -> Unit
) {
    val texts = LocalTexts.current
    var title by remember { mutableStateOf(task?.title.orEmpty()) }
    var tags by remember { mutableStateOf(task?.contextTags ?: defaultTags) }
    var pendingTag by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(task?.note.orEmpty()) }
    var status by remember { mutableStateOf(task?.status ?: TaskStatus.TODO) }
    var repeats by remember { mutableStateOf(task?.recurrenceRule != null) }
    var repeat by remember { mutableStateOf(task?.recurrenceRule?.let { RepeatInput(it, texts) } ?: RepeatInput()) }
    // A single day of a repeating task is due on that day
    val hasDue = task?.recurrenceTemplateId == null && !repeats
    var due by remember { mutableStateOf(task?.dueDate?.let { formatDayInput(it, texts) }.orEmpty()) }
    val parsedDue = if (due.isBlank()) null else parseDay(due, texts)
    var failure by remember { mutableStateOf<Phrase?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val titleFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    LaunchedEffect(Unit) { titleFocus.requestFocus() }
    LaunchedEffect(repeats, repeat.frequency, repeat.endType) {
        // In a small window the fields that just appeared would be out of sight
        if (repeats && task == null) {
            withFrameNanos {}
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    LaunchedEffect(title, tags, pendingTag, note, status, repeats, repeat, due) { failure = null }

    val rule = if (repeats) repeat.toRule(texts) else null
    val valid = title.isNotBlank() && (!repeats || rule != null) && (!hasDue || parsedDue !is Parsed.Invalid)

    fun save() {
        if (!valid || saving) return
        saving = true
        // A tag that was typed but not confirmed with Enter counts too
        val allTags = cleanContextTags(tags + pendingTag)
        val input = TaskInput(title.trim(), allTags, note, status.takeIf { !repeats }, rule, (parsedDue as? Parsed.Valid)?.value?.takeIf { hasDue })
        scope.launch {
            failure = onSave(input).exceptionOrNull()?.asPhrase()
            saving = false
        }
    }

    TimewDialog(
        title = when {
            task == null -> texts.tasks.new
            task.recurrenceRule != null -> texts.tasks.editRepeating
            else -> texts.tasks.edit
        },
        confirmText = if (task == null) texts.tasks.create else texts.common.save,
        confirmEnabled = valid && !saving,
        onConfirm = ::save,
        onDismiss = onDismiss,
    ) {
        Column(Modifier.verticalScroll(scrollState), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(texts.tasks.title) },
                isError = task != null && title.isBlank(),
                supportingText = if (task != null && title.isBlank()) ({ Text(texts.tasks.titleMissing) }) else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus)
                    .fieldName(texts.tasks.title, texts.tasks.titleMissing.takeIf { task != null && title.isBlank() }),
                colors = timewFieldColors(onCard = false),
            )
            Labelled(task?.let { texts.tasks.timerTagsBesides(it.tag) } ?: texts.tasks.timerTags) {
                TagSelector(
                    selectedTags = tags,
                    availableTags = suggestedTags,
                    onTagAdded = { tags = tags + it },
                    onTagRemoved = { tags = tags - it },
                    onPendingTextChange = { pendingTag = it },
                    onSubmit = ::save,
                )
            }
            if (task != null && !repeats) {
                Labelled(texts.tasks.state) {
                    SegmentedChoice(TaskStatus.entries, status, onSelect = { status = it }, label = { it.label(texts) })
                }
            }
            if (hasDue) DueField(due, parsedDue, onChange = { due = it }, onSubmit = ::save)
            NoteField(note, onChange = { note = it })
            if (task == null) CheckRow(texts.tasks.repeating, repeats) { repeats = it }
            if (repeats) RepeatFields(repeat, onChange = { repeat = it }, onSubmit = ::save)
            failure?.let { FailureText(it.say(texts)) }
        }
    }
}

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = LocalTimewColors.current.textSecondary)
        content()
    }
}

@Composable
private fun DueField(text: String, parsed: Parsed<LocalDate>?, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val texts = LocalTexts.current
    val error = (parsed as? Parsed.Invalid)?.reason?.say(texts)
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(texts.tasks.dueOptional) },
        trailingIcon = {
            DatePickerButton(texts.tasks.pickDue, (parsed as? Parsed.Valid)?.value, onPick = { onChange(formatDayInput(it, texts)) })
        },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        modifier = Modifier.width(280.dp).fieldName(texts.tasks.due, error),
        colors = timewFieldColors(onCard = false),
    )
}

@Composable
private fun NoteField(note: String, onChange: (String) -> Unit) {
    val texts = LocalTexts.current
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        label = { Text(texts.common.note) },
        minLines = 2,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth().fieldName(texts.common.note).onPreviewKeyEvent {
            // A field of several lines would take Tab as text and never let go of the focus
            if (it.key != Key.Tab) return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) {
                focusManager.moveFocus(if (it.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
            }
            true
        },
        colors = timewFieldColors(onCard = false),
    )
}

@Composable
private fun RepeatFields(repeat: RepeatInput, onChange: (RepeatInput) -> Unit, onSubmit: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    Labelled(texts.tasks.repeats) {
        SegmentedChoice(
            options = RecurrenceFrequency.entries,
            selected = repeat.frequency,
            onSelect = { onChange(repeat.copy(frequency = it)) },
            label = {
                when (it) {
                    RecurrenceFrequency.DAILY -> texts.tasks.everyDay
                    RecurrenceFrequency.WEEKDAYS -> texts.tasks.weekdays
                    RecurrenceFrequency.WEEKLY -> texts.tasks.certainDays
                }
            },
        )
    }
    if (repeat.frequency == RecurrenceFrequency.WEEKLY) {
        WeekdayPicker(repeat.days, onChange = { onChange(repeat.copy(days = it)) })
        if (repeat.daysMissing) {
            Text(texts.tasks.pickOneDay, style = MaterialTheme.typography.bodyMedium, color = colors.destructive)
        }
    }
    Labelled(texts.tasks.ends) {
        SegmentedChoice(
            options = RecurrenceEndType.entries,
            selected = repeat.endType,
            onSelect = { onChange(repeat.copy(endType = it)) },
            label = {
                when (it) {
                    RecurrenceEndType.FOREVER -> texts.tasks.never
                    RecurrenceEndType.UNTIL_DATE -> texts.tasks.onDate
                    RecurrenceEndType.AFTER_OCCURRENCES -> texts.tasks.afterTimes
                }
            },
        )
    }
    val done = KeyboardActions(onDone = { onSubmit() })
    val doneOptions = KeyboardOptions(imeAction = ImeAction.Done)
    when (repeat.endType) {
        RecurrenceEndType.FOREVER -> {}
        RecurrenceEndType.UNTIL_DATE -> OutlinedTextField(
            value = repeat.endDate,
            onValueChange = { onChange(repeat.copy(endDate = it)) },
            label = { Text(texts.tasks.lastDay) },
            trailingIcon = {
                DatePickerButton(texts.tasks.pickLastDay, repeat.parsedEndDate(texts), onPick = { onChange(repeat.copy(endDate = formatDayInput(it, texts))) })
            },
            isError = repeat.endDateInvalid(texts) && repeat.endDate.isNotBlank(),
            supportingText = {
                Text((parseDay(repeat.endDate, texts) as? Parsed.Invalid)?.reason?.say(texts) ?: texts.tasks.lastDayHint)
            },
            singleLine = true,
            keyboardOptions = doneOptions,
            keyboardActions = done,
            modifier = Modifier.width(280.dp).fieldName(texts.tasks.lastDay, (parseDay(repeat.endDate, texts) as? Parsed.Invalid)?.reason?.say(texts).takeIf { repeat.endDate.isNotBlank() }),
            colors = timewFieldColors(onCard = false),
        )
        RecurrenceEndType.AFTER_OCCURRENCES -> OutlinedTextField(
            value = repeat.count,
            onValueChange = { text -> onChange(repeat.copy(count = text.filter { it.isDigit() })) },
            label = { Text(texts.tasks.numberOfTimes) },
            isError = repeat.countInvalid && repeat.count.isNotBlank(),
            supportingText = if (repeat.countInvalid) ({ Text(texts.tasks.oneOrMore) }) else null,
            singleLine = true,
            keyboardOptions = doneOptions,
            keyboardActions = done,
            modifier = Modifier.width(280.dp).fieldName(texts.tasks.numberOfTimes, texts.tasks.oneOrMore.takeIf { repeat.countInvalid && repeat.count.isNotBlank() }),
            colors = timewFieldColors(onCard = false),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdayPicker(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..7).forEach { day ->
            DayToggle(kotlinx.datetime.DayOfWeek(day), day in days) { on -> onChange(if (on) days + day else days - day) }
        }
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .focusRing(focused)
            .toggleable(checked, interactionSource, LocalIndication.current, role = Role.Checkbox, onValueChange = onChange)
            .heightIn(min = TimewDimensions.controlHeight)
            .padding(horizontal = 8.dp),
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.selected,
                    checkmarkColor = colors.onSelected,
                    uncheckedColor = colors.textSecondary,
                ),
            )
        }
        Text(text, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}

/** Asks before [task] is deleted and says what goes with it. */
@Composable
internal fun DeleteTaskDialog(task: Task, tracked: Duration?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    val repeating = task.recurrenceRule != null
    TimewDialog(
        title = if (repeating) texts.tasks.deleteRepeatingTitle else texts.tasks.deleteTitle,
        confirmText = texts.common.delete,
        confirmKind = ButtonKind.DESTRUCTIVE,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    ) {
        val colors = LocalTimewColors.current
        Text(texts.tasks.quoted(task.title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            text = when {
                repeating -> texts.tasks.deletedRepeating
                task.note.isNotBlank() -> texts.tasks.deletedWithNote
                else -> texts.tasks.deleted
            } + if (tracked == null) "" else " " + texts.tasks.timeStays(formatDurationCompact(tracked)),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
    }
}
