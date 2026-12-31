package com.timewgui.ui.screens

import com.timewgui.ui.components.SingleLine
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.isOpen
import com.timewgui.domain.isOverdue
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.RunningBadge
import com.timewgui.ui.components.TagSwatch
import com.timewgui.ui.components.TimerToggle
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.focusRing
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.rowButton
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import kotlinx.datetime.LocalDate
import kotlin.time.Duration

/** Below this width tags go under the title and the note is left out. */
private val WideTasks = 860.dp

/** What can be done with a task from its row. */
internal class TaskActions(
    val onEdit: (Task) -> Unit,
    val onDelete: (Task) -> Unit,
    val onMove: (Task, TaskStatus) -> Unit,
    val onStart: (Task) -> Unit,
    val onStop: () -> Unit,
    val onPlan: (Task, PlanAction) -> Unit,
    /** Changes places with the shown task before or after it. */
    val onShift: (Task, up: Boolean) -> Unit,
)

@Composable
internal fun TaskRow(
    task: Task,
    today: LocalDate,
    dateText: String,
    tracked: Duration?,
    running: Boolean,
    tagColor: (String) -> Color,
    actions: TaskActions,
    plans: List<PlanAction>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    menuModifier: Modifier = Modifier,
    /** To drag the row with. Its place stays empty in rows that can't be moved. */
    handle: @Composable () -> Unit = {}
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val repeating = task.recurrenceRule != null
    val open = task.isOpen
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideTasks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .rowButton(colors.textOnCardPrimary, texts.common.edit) { actions.onEdit(task) }
                .heightIn(min = 42.dp)
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) { handle() }
            Box(Modifier.width(38.dp), contentAlignment = Alignment.CenterStart) {
                if (!repeating && task.status != TaskStatus.ARCHIVED) {
                    DoneCheckbox(task.title, task.status == TaskStatus.DONE) { done ->
                        actions.onMove(task, if (done) TaskStatus.DONE else TaskStatus.TODO)
                    }
                }
            }
            Column(Modifier.weight(1.9f).padding(end = 12.dp)) {
                TitleLine(task, running)
                if (!wide && task.contextTags.isNotEmpty()) TagLine(task.contextTags, tagColor)
            }
            if (wide) {
                Box(Modifier.weight(0.8f).padding(end = 12.dp)) { TagLine(task.contextTags, tagColor) }
                SingleLine(task.note.replace('\n', ' '), colors.textOnCardSecondary, Modifier.weight(1f).padding(end = 12.dp))
            }
            Text(
                text = task.recurrenceRule?.let { ruleDescription(it, texts) } ?: dateText,
                color = if (task.isOverdue(today)) colors.warningOnCard else colors.textOnCardSecondary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                // Wide enough for "Overdue, Wed 30 Dec 2026", which takes two lines where there is less room. A day
                // for which the task is planned comes below
                modifier = Modifier.width(if (repeating) 210.dp else if (wide) 188.dp else 146.dp).padding(end = 8.dp)
            )
            Text(
                text = tracked?.let(::formatDurationCompact).orEmpty(),
                style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
                color = colors.textOnCardPrimary,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(76.dp).padding(end = 8.dp)
            )
            Box(Modifier.size(32.dp)) {
                if (running || (open && !repeating)) {
                    TimerToggle(
                        running = running,
                        label = if (running) texts.tasks.stopTimerFor(task.title) else texts.tasks.startTimerFor(task.title),
                        onStart = { actions.onStart(task) },
                        onStop = actions.onStop
                    )
                }
            }
            TaskMenu(task, actions, plans, canMoveUp, canMoveDown, menuModifier)
        }
    }
}

@Composable
private fun TitleLine(task: Task, running: Boolean) {
    val colors = LocalTimewColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (running) RunningBadge()
        SingleLine(
            task.title,
            if (task.status == TaskStatus.DONE) colors.textOnCardSecondary else colors.textOnCardPrimary,
            Modifier.weight(1f, fill = false),
            MaterialTheme.typography.bodyMedium.copy(fontWeight = if (running) FontWeight.Bold else FontWeight.Medium)
        )
        if (task.recurrenceTemplateId != null) {
            Icon(TimewIcons.Repeat, contentDescription = LocalTexts.current.tasks.repeats, tint = colors.textOnCardSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TagLine(tags: List<String>, tagColor: (String) -> Color) {
    if (tags.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        TagSwatch(tagColor(tags.first()))
        SingleLine(tags.joinToString(), LocalTimewColors.current.textOnCardSecondary, Modifier.padding(start = 9.dp))
    }
}

@Composable
private fun DoneCheckbox(title: String, done: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    var focused by remember { mutableStateOf(false) }
    Checkbox(
        checked = done,
        onCheckedChange = onChange,
        colors = CheckboxDefaults.colors(
            checkedColor = colors.successOnCard,
            checkmarkColor = colors.cardSurface,
            uncheckedColor = colors.textOnCardSecondary,
        ),
        modifier = Modifier
            .size(32.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusRing(focused, color = colors.textOnCardPrimary)
            .semantics { contentDescription = texts.tasks.markDone(title) }
    )
}

/** Every action on a task, so that moving it to another state needs neither the mouse nor the edit dialog. */
@Composable
private fun TaskMenu(
    task: Task, actions: TaskActions, plans: List<PlanAction>, canMoveUp: Boolean, canMoveDown: Boolean, modifier: Modifier
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(text: String, color: Color = colors.textPrimary, onClick: () -> Unit) {
        val interactionSource = remember { MutableInteractionSource() }
        val focused by interactionSource.collectIsFocusedAsState()
        DropdownMenuItem(
            interactionSource = interactionSource,
            text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = color) },
            onClick = {
                open = false
                onClick()
            },
            modifier = Modifier.heightIn(max = TimewDimensions.controlHeight).focusRing(focused)
        )
    }

    Box {
        TimewIconButton(TimewIcons.MoreVert, texts.tasks.menu(task.title), { open = true }, modifier, tint = colors.textOnCardSecondary)
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = colors.bgSecondary,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Item(texts.tasks.editMenu) { actions.onEdit(task) }
            plans.forEach { plan -> Item(plan.label(texts)) { actions.onPlan(task, plan) } }
            if (canMoveUp || canMoveDown) {
                HorizontalDivider(color = colors.border)
                if (canMoveUp) Item(texts.tasks.moveUp) { actions.onShift(task, true) }
                if (canMoveDown) Item(texts.tasks.moveDown) { actions.onShift(task, false) }
            }
            if (task.recurrenceRule == null) {
                HorizontalDivider(color = colors.border)
                TaskStatus.entries.filter { it != task.status }.forEach { status ->
                    Item(status.moveLabel(texts)) { actions.onMove(task, status) }
                }
            }
            HorizontalDivider(color = colors.border)
            Item(texts.tasks.deleteMenu, colors.destructive) { actions.onDelete(task) }
        }
    }
}
