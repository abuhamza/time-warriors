package com.timewgui.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Task
import com.timewgui.ui.components.ListCheckRow
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewDialog
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.TaskViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private const val ADD_LABEL = "Add a task for today"

/** The field for a new task. It lives outside the list, so that scrolling doesn't lose what was typed. */
@Stable
internal class QuickAdd(private val taskViewModel: TaskViewModel, private val scope: CoroutineScope) {
    val focus = FocusRequester()
    var text by mutableStateOf("")
        private set
    var failure by mutableStateOf<String?>(null)
        private set
    private var isSaving = false

    fun type(new: String) {
        text = new
        failure = null
    }

    /** Keeps the text until it is stored. A second Enter meanwhile does nothing. */
    fun submit(tags: List<String>, today: LocalDate) {
        val submitted = text
        if (submitted.isBlank() || isSaving) return
        isSaving = true
        scope.launch {
            try {
                taskViewModel.createTask(submitted.trim(), tags, planned = today)
                    .onSuccess { if (text == submitted) text = "" }
                    .onFailure { failure = it.message ?: "The task couldn't be saved." }
            } finally {
                isSaving = false
            }
        }
    }
}

/** Today's [tasks] with what was [left] from an earlier day, and the field for a new one. */
internal fun LazyListScope.todayList(
    host: TaskListHost,
    tasks: List<Task>,
    left: List<Task>,
    quickAdd: QuickAdd,
    defaultTags: List<String>,
    tagColor: (String) -> Color,
    onAddLeft: () -> Unit,
    onChooseLeft: () -> Unit,
    onDismissLeft: () -> Unit
) {
    item(key = "tasks for today") {
        Text(
            "Tasks for today",
            style = MaterialTheme.typography.titleMedium,
            color = LocalTimewColors.current.textPrimary,
            modifier = Modifier.padding(start = 20.dp, bottom = 8.dp).semantics { heading() }
        )
    }
    if (left.isNotEmpty()) item(key = "left from earlier") {
        TableSheet(first = true, last = false) { LeftRow(left.size, onAddLeft, onChooseLeft, onDismissLeft) }
    }
    if (tasks.isEmpty()) item(key = "nothing planned") {
        TableSheet(first = left.isEmpty(), last = false) {
            Text(
                "Nothing planned yet. What do you want to get done today?",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalTimewColors.current.textOnCardSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
    itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
        host.Row(task, first = index == 0 && left.isEmpty(), last = false, tagColor) { it.dateTextOnToday(host.today) }
    }
    item(key = "new task") {
        TableSheet(first = false, last = true) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                CompactField(
                    value = quickAdd.text,
                    onValueChange = quickAdd::type,
                    label = ADD_LABEL,
                    placeholder = ADD_LABEL,
                    error = quickAdd.failure,
                    onEnter = { quickAdd.submit(defaultTags, host.today) },
                    modifier = Modifier.fillMaxWidth().focusRequester(quickAdd.focus)
                )
                quickAdd.failure?.let { SettingError(it, Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeftRow(count: Int, onAdd: () -> Unit, onChoose: () -> Unit, onDismiss: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (count == 1) "1 task left from earlier" else "$count tasks left from earlier",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textOnCardPrimary,
            modifier = Modifier.weight(1f)
        )
        TimewButton(if (count == 1) "Add to today" else "Add all", onAdd)
        if (count > 1) TimewButton("Choose…", onChoose)
        TimewButton("Dismiss", onDismiss)
    }
}

/** Lets the user pick which of the [tasks] left from earlier to plan for today. All are ticked at first. */
@Composable
internal fun LeftTasksDialog(tasks: List<Task>, onConfirm: (chosen: Set<String>, others: Set<String>) -> Unit, onDismiss: () -> Unit) {
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    val ids = tasks.map { it.id }.toSet()
    val chosen = ids - skipped
    TimewDialog(
        title = "Left from earlier",
        confirmText = if (chosen.isEmpty()) "Add none" else "Add ${chosen.size} to today",
        onConfirm = { onConfirm(chosen, ids - chosen) },
        onDismiss = onDismiss
    ) {
        Text(
            "Tick what you want to do today. The others stay on the Tasks screen, and you won't be asked about them again.",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textSecondary
        )
        LazyColumn(Modifier.heightIn(max = 280.dp)) {
            items(tasks, key = { it.id }) { task ->
                ListCheckRow(task.title, task.id in chosen) { checked -> skipped = if (checked) skipped - task.id else skipped + task.id }
            }
        }
    }
}

/** After an action that took its own button away. */
internal fun CoroutineScope.focusOn(quickAdd: QuickAdd) {
    launch { quickAdd.focus.requestSoon() }
}
