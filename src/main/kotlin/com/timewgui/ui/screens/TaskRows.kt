package com.timewgui.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Stop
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.ui.components.TagSwatch
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.focusRing
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.rowButton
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
)

@Composable
internal fun TaskRow(
    task: Task,
    today: LocalDate,
    tracked: Duration?,
    running: Boolean,
    tagColor: (String) -> Color,
    actions: TaskActions
) {
    val colors = LocalTimewColors.current
    val repeating = task.recurrenceRule != null
    val open = task.status == TaskStatus.TODO || task.status == TaskStatus.IN_PROGRESS
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideTasks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .rowButton(colors.textOnCardPrimary, "Edit") { actions.onEdit(task) }
                .heightIn(min = 42.dp)
                .padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                text = task.recurrenceRule?.let(::ruleDescription) ?: task.dateText(today),
                color = if (task.isOverdue(today)) colors.warningOnCard else colors.textOnCardSecondary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (repeating) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(if (repeating) 210.dp else 146.dp).padding(end = 8.dp)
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
                // One button for both, so that it keeps the keyboard focus when the timer starts
                if (running || (open && !repeating)) {
                    var lastClick by remember { mutableStateOf(0L) }
                    TimewIconButton(
                        icon = if (running) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        label = if (running) "Stop timer for ${task.title}" else "Start timer for ${task.title}",
                        onClick = {
                            // The second half of a double click must not undo the first
                            val now = System.currentTimeMillis()
                            val again = now - lastClick < 500
                            lastClick = now
                            if (!again) if (running) actions.onStop() else actions.onStart(task)
                        },
                        tint = if (running) colors.accentOnCard else colors.textOnCardSecondary
                    )
                }
            }
            TaskMenu(task, actions)
        }
    }
}

@Composable
private fun TitleLine(task: Task, running: Boolean) {
    val colors = LocalTimewColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (running) {
            Text(
                "Running",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSelected,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(TimewDimensions.borderRadiusControl))
                    .background(colors.selected)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
        SingleLine(
            task.title,
            if (task.status == TaskStatus.DONE) colors.textOnCardSecondary else colors.textOnCardPrimary,
            Modifier.weight(1f, fill = false),
            MaterialTheme.typography.bodyMedium.copy(fontWeight = if (running) FontWeight.Bold else FontWeight.Medium)
        )
        if (task.recurrenceTemplateId != null) {
            Icon(Icons.Outlined.Repeat, contentDescription = "Repeats", tint = colors.textOnCardSecondary, modifier = Modifier.size(16.dp))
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
private fun SingleLine(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium
) {
    Text(text, modifier, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun DoneCheckbox(title: String, done: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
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
            .semantics { contentDescription = "Done: $title" }
    )
}

/** Every action on a task, so that moving it to another state needs neither the mouse nor the edit dialog. */
@Composable
private fun TaskMenu(task: Task, actions: TaskActions) {
    val colors = LocalTimewColors.current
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
        TimewIconButton(Icons.Outlined.MoreVert, "Edit, move or delete ${task.title}", { open = true }, tint = colors.textOnCardSecondary)
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = colors.bgSecondary,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Item("Edit…") { actions.onEdit(task) }
            if (task.recurrenceRule == null) {
                HorizontalDivider(color = colors.border)
                TaskStatus.entries.filter { it != task.status }.forEach { status ->
                    Item(if (status == TaskStatus.ARCHIVED) "Archive" else "Move to ${status.label.lowercase()}") {
                        actions.onMove(task, status)
                    }
                }
            }
            HorizontalDivider(color = colors.border)
            Item("Delete…", colors.destructive) { actions.onDelete(task) }
        }
    }
}
