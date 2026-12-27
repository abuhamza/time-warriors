package com.timewgui.ui.screens

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.Notice
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.StaleNotice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.rememberMinute
import com.timewgui.ui.components.rememberToday
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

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
    /** True after the shortcut for a new task, until [onCreateShown]. */
    createRequested: Boolean,
    onCreateShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    var dialog by remember { mutableStateOf<OpenDialog?>(null) }
    // Take the focus from a row that is gone: the menu of the row next to it, or else the button above the list
    var focusNext by remember { mutableStateOf<String?>(null) }
    val nextFocus = remember { FocusRequester() }
    val createFocus = remember { FocusRequester() }
    // Also what was changed in the terminal
    val minute by rememberMinute(timerViewModel)
    val isFocused = LocalWindowInfo.current.isWindowFocused
    val scope = rememberCoroutineScope()
    val today = rememberToday()

    LaunchedEffect(createRequested) {
        if (!createRequested) return@LaunchedEffect
        if (dialog == null) dialog = OpenDialog.Create
        onCreateShown()
    }
    LaunchedEffect(today) { taskViewModel.generateInstancesForToday() }
    LaunchedEffect(timerViewModel.activeInterval, minute, isFocused, taskViewModel.tasks) { taskViewModel.refreshTimeAggregation() }

    val runningTask = taskViewModel.runningTask(timerViewModel.activeInterval?.tags.orEmpty())
    val sections = remember(taskViewModel.tasks, filter, today, runningTask?.id) {
        taskSections(taskViewModel.tasks, filter, today, runningTask?.id)
    }
    val rows by rememberUpdatedState(sections.flatMap { it.tasks })
    fun focusNextTo(task: Task) {
        val index = rows.indexOfFirst { it.id == task.id }
        focusNext = (rows.getOrNull(index + 1) ?: rows.getOrNull(index - 1))?.id
        scope.launch { if (focusNext == null || !nextFocus.requestSoon()) createFocus.requestSoon() }
    }
    val actions = remember(taskViewModel, timerViewModel) {
        TaskActions(
            onEdit = { dialog = OpenDialog.Edit(it) },
            onDelete = { dialog = OpenDialog.Delete(it) },
            onMove = { task, status ->
                if (status == TaskStatus.ARCHIVED || filter != TaskFilter.ALL) focusNextTo(task)
                taskViewModel.updateStatus(task.id, status)
            },
            onStart = { taskViewModel.startTimerForTask(it, timerViewModel) },
            onStop = timerViewModel::stopTimer
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 4.dp)) {
                ScreenHeader("Tasks", Modifier.padding(bottom = 8.dp)) {
                    TimewButton("New task", { dialog = OpenDialog.Create }, Modifier.focusRequester(createFocus), kind = ButtonKind.PRIMARY, icon = Icons.Outlined.Add)
                }
                taskViewModel.unreadableFile?.let {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        Notice(Icons.Outlined.Warning, colors.destructive, "Your earlier tasks couldn't be read. They are kept in $it.")
                    }
                }
                if (taskViewModel.timesFailed) {
                    StaleNotice(Modifier.padding(bottom = 12.dp), "Couldn't refresh. The times may be out of date.", taskViewModel::refreshTimeAggregation)
                }
                SegmentedChoice(TaskFilter.entries, filter, onSelect = { filter = it }, label = { it.label })
            }
        }
        if (sections.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.padding(top = 8.dp)) {
                    TableSheet(first = true, last = true) { EmptyState(
                            if (filter == TaskFilter.ALL && taskViewModel.unreadableFile != null) "No other tasks yet." else filter.emptyText
                        ) }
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
                        actions = actions,
                        menuModifier = if (task.id == focusNext) Modifier.focusRequester(nextFocus) else Modifier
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
                taskViewModel.createTask(it.title, it.contextTags, it.note, it.rule).onSuccess { dialog = null }
            },
            onDismiss = { dialog = null }
        )
        is OpenDialog.Edit -> TaskDialog(
            task = open.task,
            defaultTags = emptyList(),
            suggestedTags = tagViewModel.activeTags,
            onSave = {
                taskViewModel.updateTask(
                    open.task.copy(title = it.title, contextTags = it.contextTags, note = it.note, recurrenceRule = it.rule),
                    it.status ?: open.task.status
                ).onSuccess { dialog = null }
            },
            onDismiss = { dialog = null }
        )
        is OpenDialog.Delete -> DeleteTaskDialog(
            task = open.task,
            tracked = taskViewModel.timePerTask[open.task.id],
            onConfirm = {
                focusNextTo(open.task)
                if (open.task.recurrenceRule != null) taskViewModel.deleteTemplate(open.task.id)
                else taskViewModel.deleteTask(open.task.id)
                dialog = null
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
