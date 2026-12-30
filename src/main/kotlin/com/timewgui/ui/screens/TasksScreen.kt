package com.timewgui.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.ButtonKind
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.StaleNotice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.rememberToday
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.AppState
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimerViewModel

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
    val list = rememberLazyListState()
    val createFocus = remember { FocusRequester() }
    val host = rememberTaskListHost(taskViewModel, timerViewModel, list, createFocus)
    val today = rememberToday()

    LaunchedEffect(createRequested) {
        if (!createRequested) return@LaunchedEffect
        if (host.dialog == null) host.dialog = OpenDialog.Create
        onCreateShown()
    }

    val runningTask = taskViewModel.runningTask(timerViewModel.activeInterval?.tags.orEmpty())
    val sections = remember(taskViewModel.tasks, filter) { taskSections(taskViewModel.tasks, filter) }
    host.Update(
        rows = remember(sections) { sections.flatMap { it.tasks } },
        groups = remember(sections) { sections.filter { it.canBeSorted }.map { it.tasks } },
        today = today,
        runningId = runningTask?.id,
        leavesOnUnplan = false,
        leavesOnMove = { it == TaskStatus.ARCHIVED || filter != TaskFilter.ALL }
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
            .onGloballyPositioned(host.reorder::placeList),
        state = list,
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 4.dp)) {
                ScreenHeader("Tasks", Modifier.padding(bottom = 8.dp)) {
                    TimewButton("New task", { host.dialog = OpenDialog.Create }, Modifier.focusRequester(createFocus), kind = ButtonKind.PRIMARY, icon = TimewIcons.Add)
                }
                UnreadableTasksNotice(taskViewModel, Modifier.padding(bottom = 12.dp))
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
                host.Row(task, first = index == 0, last = index == section.tasks.lastIndex, tagViewModel::getColorForTag)
            }
        }
    }

    host.Dialogs(appState.defaultContextTags, tagViewModel.activeTags)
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
