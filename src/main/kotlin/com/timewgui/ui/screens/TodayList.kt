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
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import com.timewgui.ui.components.ListCheckRow
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewDialog
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.viewmodel.TaskViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The field for a new task. It lives outside the list, so that scrolling doesn't lose what was typed. */
@Stable
internal class QuickAdd(private val taskViewModel: TaskViewModel, private val scope: CoroutineScope) {
    val focus = FocusRequester()
    var text by mutableStateOf("")
        private set
    var failure by mutableStateOf<Phrase?>(null)
        private set
    private var isSaving = false

    fun takeFocus() {
        scope.launch { focus.requestSoon() }
    }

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
                    .onFailure { failure = it.asPhrase { texts -> texts.errors.taskNotSaved } }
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
            LocalTexts.current.today.title,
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
                LocalTexts.current.today.nothingPlanned,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalTimewColors.current.textOnCardSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
    itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
        host.Row(task, first = index == 0 && left.isEmpty(), last = false, tagColor) { it.dateTextOnToday(host.today, LocalTexts.current) }
    }
    item(key = "new task") {
        TableSheet(first = false, last = true) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                CompactField(
                    value = quickAdd.text,
                    onValueChange = quickAdd::type,
                    label = LocalTexts.current.today.addTask,
                    placeholder = LocalTexts.current.today.addTask,
                    error = quickAdd.failure?.say(LocalTexts.current),
                    onEnter = { quickAdd.submit(defaultTags, host.today) },
                    modifier = Modifier.fillMaxWidth().focusRequester(quickAdd.focus)
                )
                quickAdd.failure?.let { SettingError(it.say(LocalTexts.current), Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeftRow(count: Int, onAdd: () -> Unit, onChoose: () -> Unit, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            texts.today.left(count),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textOnCardPrimary,
            modifier = Modifier.weight(1f)
        )
        TimewButton(if (count == 1) texts.today.addOne else texts.today.addAll, onAdd)
        if (count > 1) TimewButton(texts.today.choose, onChoose)
        TimewButton(texts.common.dismiss, onDismiss)
    }
}

/** Lets the user pick which of the [tasks] left from earlier to plan for today. All are ticked at first. */
@Composable
internal fun LeftTasksDialog(tasks: List<Task>, onConfirm: (chosen: Set<String>) -> Unit, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    var skipped by remember { mutableStateOf(emptySet<String>()) }
    val chosen = tasks.map { it.id }.toSet() - skipped
    TimewDialog(
        title = texts.today.chooseTitle,
        confirmText = if (chosen.isEmpty()) texts.today.addNone else texts.today.addChosen(chosen.size),
        onConfirm = { onConfirm(chosen) },
        onDismiss = onDismiss
    ) {
        Text(
            texts.today.chooseHint,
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
