package com.timewgui.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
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
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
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
    val texts = LocalTexts.current
    var selectedDates by remember { mutableStateOf(emptySet<LocalDate>()) }
    var label by remember { mutableStateOf(texts.days.vacation) }

    TimewDialog(
        title = texts.days.reviewTitle,
        confirmText = texts.days.add(selectedDates.size),
        confirmEnabled = selectedDates.isNotEmpty(),
        onConfirm = { onExcludeSelected(selectedDates.sorted(), label) },
        onDismiss = onDismiss,
    ) {
        Text(
            text = texts.days.review,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text(texts.settings.reason) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().fieldName(texts.settings.reason),
            colors = timewFieldColors(onCard = false),
        )
        LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
            if (unreviewedDays.size > 1) {
                item {
                    ListCheckRow(texts.days.all(unreviewedDays.size), selectedDates.size == unreviewedDays.size) { all ->
                        selectedDates = if (all) unreviewedDays.toSet() else emptySet()
                    }
                }
            }
            items(unreviewedDays) { date ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ListCheckRow(formatDay(date, texts), date in selectedDates, Modifier.weight(1f)) { checked ->
                        selectedDates = if (checked) selectedDates + date else selectedDates - date
                    }
                    TimewIconButton(TimewIcons.ArrowForward, texts.days.openToAddTime(formatDay(date, texts)), { onOpenDay(date) })
                }
            }
        }
    }
}

@Composable
internal fun ListCheckRow(text: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .focusRing(focused)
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
        SingleLine("  $text", colors.textPrimary)
    }
}
