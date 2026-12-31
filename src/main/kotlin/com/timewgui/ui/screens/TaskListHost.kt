package com.timewgui.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.onListAnyway
import com.timewgui.ui.components.DragHandle
import com.timewgui.ui.components.Notice
import com.timewgui.ui.components.ReorderState
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.rememberMinute
import com.timewgui.ui.components.reorderRow
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.TaskViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The one dialog that can be open. */
internal sealed interface OpenDialog {
    data object Create : OpenDialog
    data class Edit(val task: Task) : OpenDialog
    data class Delete(val task: Task) : OpenDialog
}

/** What the tasks on the home screen and those on their own screen have in common: rows, dialogs, order and focus. */
@Stable
internal class TaskListHost(
    private val taskViewModel: TaskViewModel,
    private val timerViewModel: TimerViewModel,
    val reorder: ReorderState,
    private val scope: CoroutineScope,
    /** Gets the focus when no row is left to take it. */
    private val fallbackFocus: FocusRequester,
) {
    var dialog by mutableStateOf<OpenDialog?>(null)
    var today by mutableStateOf(LocalDate.fromEpochDays(0))
        private set
    var runningId by mutableStateOf<String?>(null)
        private set
    private var onListAnyway by mutableStateOf(emptySet<String>())

    /** The shown tasks that can change places with each other. */
    private var groups by mutableStateOf(emptyList<List<Task>>())
    private var rows by mutableStateOf(emptyList<Task>())

    /** Whether a task goes from the shown ones when it gets this state, or is taken off today's list. */
    private var leavesOnMove: (TaskStatus) -> Boolean = { false }
    private var leavesOnUnplan = false

    // Take the focus from a row that is gone: the menu of the row next to it
    private var focusNext by mutableStateOf<String?>(null)
    private val nextFocus = FocusRequester()

    val actions = TaskActions(
        onEdit = { dialog = OpenDialog.Edit(it) },
        onDelete = { dialog = OpenDialog.Delete(it) },
        onMove = { task, status ->
            if (leavesOnMove(status)) focusNextTo(task)
            taskViewModel.updateStatus(task.id, status)
        },
        onStart = { taskViewModel.startTimerForTask(it, timerViewModel) },
        onStop = timerViewModel::stopTimer,
        onPlan = { task, action ->
            if (leavesOnUnplan && action == PlanAction.REMOVE) focusNextTo(task)
            taskViewModel.plan(setOf(task.id), if (action == PlanAction.ADD) today else null)
        },
        onShift = { task, up -> neighbour(task, up)?.let { taskViewModel.move(task.id, it.id, after = !up) } }
    )

    private fun neighbour(task: Task, up: Boolean): Task? {
        val group = groups.find { group -> group.any { it.id == task.id } } ?: return null
        return group.getOrNull(group.indexOfFirst { it.id == task.id } + if (up) -1 else 1)
    }

    fun focusNextTo(task: Task) {
        val index = rows.indexOfFirst { it.id == task.id }
        focusNext = (rows.getOrNull(index + 1) ?: rows.getOrNull(index - 1))?.id
        scope.launch { if (focusNext == null || !nextFocus.requestSoon()) fallbackFocus.requestSoon() }
    }

    /** Call it on every composition with what the screen shows. */
    @Composable
    fun Update(
        rows: List<Task>,
        groups: List<List<Task>>,
        today: LocalDate,
        runningId: String?,
        leavesOnUnplan: Boolean,
        leavesOnMove: (TaskStatus) -> Boolean
    ) {
        // Written before any row reads it, so that no row is drawn with older values
        this.rows = rows
        this.groups = groups
        this.today = today
        this.runningId = runningId
        this.onListAnyway = remember(taskViewModel.tasks, today, runningId) { onListAnyway(taskViewModel.tasks, today, runningId) }
        this.leavesOnUnplan = leavesOnUnplan
        this.leavesOnMove = leavesOnMove
        reorder.Effects(remember(groups) { groups.map { group -> group.map { it.id } } })

        // Also what was changed in the terminal
        val minute by rememberMinute(timerViewModel)
        val isFocused = LocalWindowInfo.current.isWindowFocused
        // Of the tasks only what decides which time is theirs, as each refresh reads all entries
        val owners = remember(taskViewModel.tasks) { taskViewModel.tasks.map { listOf(it.id, it.tag, it.recurrenceTemplateId, it.scheduledDate) } }
        val isEmpty = rows.isEmpty()
        LaunchedEffect(timerViewModel.activeInterval, minute, isFocused, owners, isEmpty) {
            if (!isEmpty) taskViewModel.refreshTimeAggregation()
        }
    }

    @Composable
    fun Row(task: Task, first: Boolean, last: Boolean, tagColor: (String) -> Color, dateText: @Composable (Task) -> String = { it.dateText(today, LocalTexts.current) }) {
        val up = neighbour(task, up = true) != null
        val down = neighbour(task, up = false) != null
        TableSheet(first, last, Modifier.reorderRow(reorder, task.id)) {
            TaskRow(
                task = task,
                today = today,
                dateText = dateText(task),
                tracked = taskViewModel.timePerTask[task.id],
                running = task.id == runningId,
                tagColor = tagColor,
                actions = actions,
                plans = planActions(task, today, onListAnyway),
                canMoveUp = up,
                canMoveDown = down,
                menuModifier = if (task.id == focusNext) Modifier.focusRequester(nextFocus) else Modifier,
                handle = {
                    if (up || down) DragHandle(reorder, task.id) { drop ->
                        taskViewModel.move(task.id, drop.targetKey as String, drop.after)
                    }
                }
            )
        }
    }

    @Composable
    fun Dialogs(defaultTags: List<String>, suggestedTags: List<String>) {
        when (val open = dialog) {
            null -> {}
            OpenDialog.Create -> TaskDialog(
                task = null,
                defaultTags = defaultTags,
                suggestedTags = suggestedTags,
                onSave = {
                    taskViewModel.createTask(it.title, it.contextTags, it.note, it.rule, due = it.due).onSuccess { dialog = null }
                },
                onDismiss = { dialog = null }
            )
            is OpenDialog.Edit -> TaskDialog(
                task = open.task,
                defaultTags = emptyList(),
                suggestedTags = suggestedTags,
                onSave = {
                    taskViewModel.updateTask(open.task, it.changesTo(open.task)).onSuccess { dialog = null }
                },
                onDismiss = { dialog = null }
            )
            is OpenDialog.Delete -> DeleteTaskDialog(
                task = open.task,
                tracked = taskViewModel.timePerTask[open.task.id],
                onConfirm = {
                    focusNextTo(open.task)
                    taskViewModel.deleteTask(open.task.id)
                    dialog = null
                },
                onDismiss = { dialog = null }
            )
        }
    }
}

@Composable
internal fun rememberTaskListHost(
    taskViewModel: TaskViewModel,
    timerViewModel: TimerViewModel,
    list: LazyListState,
    fallbackFocus: FocusRequester
): TaskListHost {
    val scope = rememberCoroutineScope()
    return remember(taskViewModel, timerViewModel, list) {
        TaskListHost(taskViewModel, timerViewModel, ReorderState(list), scope, fallbackFocus)
    }
}

/** Says where the tasks are, if they couldn't be read when the app started. */
@Composable
internal fun UnreadableTasksNotice(taskViewModel: TaskViewModel, modifier: Modifier = Modifier) {
    val file = taskViewModel.unreadableFile ?: return
    Box(modifier) {
        Notice(TimewIcons.Warning, LocalTimewColors.current.destructive, LocalTexts.current.tasks.unreadable("$file"))
    }
}
