package com.timewgui.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import kotlinx.datetime.LocalDate

/** Lets the user mark past workdays without tracked time as days off. Nothing is preselected, as it changes the balance. */
@Composable
fun UnreviewedDaysDialog(
    unreviewedDays: List<LocalDate>,
    onExcludeSelected: (selectedDates: List<LocalDate>, label: String) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalTimewColors.current
    var selectedDates by remember { mutableStateOf(emptySet<LocalDate>()) }
    var label by remember { mutableStateOf("Vacation") }

    TimewDialog(
        title = "Workdays without tracked time",
        confirmText = when (selectedDates.size) {
            0 -> "Add days off"
            1 -> "Add 1 day off"
            else -> "Add ${selectedDates.size} days off"
        },
        confirmEnabled = selectedDates.isNotEmpty(),
        onConfirm = { onExcludeSelected(selectedDates.sorted(), label) },
        onDismiss = onDismiss,
    ) {
        Text(
            text = "Each of these counts as a full day of missing hours. Select the days you had off to leave them out of the balance, or open a day to add its time.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("Reason") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = timewFieldColors(onCard = false),
        )
        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
            if (unreviewedDays.size > 1) {
                item {
                    DayCheckRow("All ${unreviewedDays.size} days", selectedDates.size == unreviewedDays.size) { all ->
                        selectedDates = if (all) unreviewedDays.toSet() else emptySet()
                    }
                }
            }
            items(unreviewedDays) { date ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DayCheckRow(formatDay(date), date in selectedDates, Modifier.weight(1f)) { checked ->
                        selectedDates = if (checked) selectedDates + date else selectedDates - date
                    }
                    TimewIconButton(Icons.AutoMirrored.Outlined.ArrowForward, "Open ${formatDay(date)} to add its time", { onOpenDay(date) })
                }
            }
        }
    }
}

@Composable
private fun DayCheckRow(text: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .then(if (focused) Modifier.border(2.dp, colors.textPrimary, RoundedCornerShape(TimewDimensions.borderRadiusControl)) else Modifier)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onValueChange = onChange,
            )
            .padding(horizontal = 6.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.selected,
                checkmarkColor = colors.onSelected,
                uncheckedColor = colors.textSecondary,
            ),
        )
        Text(text = "  $text", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
    }
}
