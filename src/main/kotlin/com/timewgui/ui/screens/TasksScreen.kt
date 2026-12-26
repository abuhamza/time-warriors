package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Task
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** The one dialog that can be open. */
private sealed interface OpenDialog {
    data object Create : OpenDialog
    data class Edit(val task: Task) : OpenDialog
    data class Delete(val task: Task) : OpenDialog
}

@Composable
fun TasksScreen(
    taskViewModel: TaskViewModel,
    timerViewModel: TimerViewModel,
    tagViewModel: TagViewModel,
    appState: AppState,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val tz = remember { TimeZone.currentSystemDefault() }
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    var dialog by remember { mutableStateOf<OpenDialog?>(null) }
    val focusRequester = remember { FocusRequester() }
    val runningMinutes by remember { derivedStateOf { timerViewModel.elapsedTime.inWholeMinutes } }
    val today by produceState(Clock.System.todayIn(tz)) {
        while (true) {
            delay(30.seconds)
            value = Clock.System.todayIn(tz)
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    LaunchedEffect(today) { taskViewModel.generateInstancesForToday() }
    LaunchedEffect(timerViewModel.activeInterval, runningMinutes, taskViewModel.tasks) { taskViewModel.refreshTimeAggregation() }

    val runningTask = taskViewModel.runningTask(timerViewModel.activeInterval?.tags.orEmpty())
    val sections = remember(taskViewModel.tasks, filter, today, runningTask?.id) {
        taskSections(taskViewModel.tasks, filter, today, runningTask?.id)
    }
    val actions = remember(taskViewModel, timerViewModel) {
        TaskActions(
            onEdit = { dialog = OpenDialog.Edit(it) },
            onDelete = { dialog = OpenDialog.Delete(it) },
            onMove = { task, status -> taskViewModel.updateStatus(task.id, status) },
            onStart = { taskViewModel.startTimerForTask(it, timerViewModel) },
            onStop = timerViewModel::stopTimer
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
            .focusRequester(focusRequester)
            .onKeyEvent {
                val isShortcut = it.type == KeyEventType.KeyDown && it.key == Key.N &&
                    !it.isCtrlPressed && !it.isAltPressed && !it.isMetaPressed
                if (isShortcut) dialog = OpenDialog.Create
                isShortcut
            }
            .focusable(),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 4.dp)) {
                ScreenHeader("Tasks", Modifier.padding(bottom = 8.dp)) {
                    TimewButton("New task", { dialog = OpenDialog.Create }, kind = ButtonKind.PRIMARY, icon = Icons.Outlined.Add)
                }
                SegmentedChoice(TaskFilter.entries, filter, onSelect = { filter = it }, label = { it.label })
            }
        }
        if (sections.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.padding(top = 8.dp)) {
                    TableSheet(first = true, last = true) { EmptyState(filter.emptyText) }
                }
            }
        }
        sections.forEach { section ->
            item(key = section.filter.name) {
                Text(
                    "${section.filter.label} (${section.tasks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp).semantics { heading() }
                )
            }
            itemsIndexed(section.tasks, key = { _, task -> task.id }) { index, task ->
                TableSheet(first = index == 0, last = index == section.tasks.lastIndex) {
                    TaskRow(
                        task = task,
                        today = today,
                        tracked = taskViewModel.timePerTask[task.id],
                        running = task.id == runningTask?.id,
                        tagColor = tagViewModel::getColorForTag,
                        actions = actions
                    )
                }
            }
        }
    }

    when (val open = dialog) {
        null -> {}
        OpenDialog.Create -> TaskDialog(
            task = null,
            defaultTags = appState.defaultContextTags,
            suggestedTags = tagViewModel.activeTags,
            onSave = {
                taskViewModel.createTask(it.title, it.contextTags, it.note, it.rule)
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        is OpenDialog.Edit -> TaskDialog(
            task = open.task,
            defaultTags = emptyList(),
            suggestedTags = tagViewModel.activeTags,
            onSave = {
                taskViewModel.updateTask(
                    open.task.copy(title = it.title, contextTags = it.contextTags, note = it.note, recurrenceRule = it.rule)
                )
                if (it.status != null && it.status != open.task.status) taskViewModel.updateStatus(open.task.id, it.status)
                dialog = null
            },
            onDismiss = { dialog = null }
        )
        is OpenDialog.Delete -> DeleteTaskDialog(
            task = open.task,
            tracked = taskViewModel.timePerTask[open.task.id],
            onConfirm = {
                if (open.task.recurrenceRule != null) taskViewModel.deleteTemplate(open.task.id)
                else taskViewModel.deleteTask(open.task.id)
                dialog = null
                // The focused row is gone, and shortcuts need the focus on this screen
                focusRequester.requestFocus()
            },
            onDismiss = { dialog = null }
        )
    }
}

private val TaskFilter.emptyText: String
    get() = when (this) {
        TaskFilter.ALL -> "No tasks yet. Create one to track time on it with one click."
        TaskFilter.IN_PROGRESS -> "Nothing in progress. Starting a task's timer moves it here."
        TaskFilter.TODO -> "Nothing to do."
        TaskFilter.DONE -> "Nothing done yet."
        TaskFilter.REPEATING -> "No repeating tasks. Tick “Repeating task” when you create one."
        TaskFilter.ARCHIVED -> "No archived tasks. Archive a task to hide it without deleting it."
    }
