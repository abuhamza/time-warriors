package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.todayIn
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Clock

/** Three letters, such as "Mon". The app's texts are English, so this is too. */
val DayOfWeek.shortName: String
    get() = java.time.DayOfWeek.of(isoDayNumber).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

/** Opens a calendar to pick a day up to [latest]. [label] names what the day is for. */
@Composable
fun DatePickerButton(label: String, selected: LocalDate?, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier, latest: LocalDate? = null) {
    val colors = LocalTimewColors.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TimewIconButton(Icons.Outlined.CalendarMonth, label, onClick = { open = true }, tint = colors.textOnCardSecondary)
        if (open) DatePickerPopup(selected, onPick = { open = false; onPick(it) }, onDismiss = { open = false }, latest = latest)
    }
}

/** The calendar on its own, below the control it is placed in. */
@Composable
fun DatePickerPopup(selected: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, latest: LocalDate? = null) {
    Popup(
        popupPositionProvider = BelowAnchor,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Calendar(selected, latest, onPick)
    }
}

/** One month. The arrow keys move between days, Page Up and Page Down between months, Enter picks. */
@Composable
private fun Calendar(selected: LocalDate?, latest: LocalDate?, onPick: (LocalDate) -> Unit) {
    val colors = LocalTimewColors.current
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    var cursor by remember { mutableStateOf(selected ?: today) }
    val cursorFocus = remember { FocusRequester() }
    // Off while the month buttons are used, so that they keep the focus
    var focusFollowsCursor by remember { mutableStateOf(true) }
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusCard)

    fun moveTo(date: LocalDate, byKey: Boolean = false) {
        focusFollowsCursor = byKey
        cursor = if (latest != null) minOf(date, latest) else date
    }
    LaunchedEffect(cursor) { if (focusFollowsCursor) cursorFocus.requestFocus() }

    Column(
        modifier = Modifier
            .clip(shape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.border, shape)
            .padding(8.dp)
    ) {
        Row(Modifier.width(DayWidth * 7), verticalAlignment = Alignment.CenterVertically) {
            TimewIconButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month", { moveTo(cursor.minus(DatePeriod(months = 1))) })
            Text(
                text = "${cursor.toJavaLocalDate().month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${cursor.year}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            TimewIconButton(
                icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                label = "Next month",
                onClick = { moveTo(cursor.plus(DatePeriod(months = 1))) },
                enabled = latest == null || firstOfMonth(cursor).plus(DatePeriod(months = 1)) <= latest
            )
        }
        Row(Modifier.clearAndSetSemantics {}) {
            DayOfWeek.entries.forEach { day ->
                Text(
                    text = day.shortName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(DayWidth).padding(vertical = 4.dp)
                )
            }
        }
        Column(
            Modifier.onPreviewKeyEvent { event ->
                val target = when (event.key) {
                    Key.DirectionLeft -> cursor.minus(DatePeriod(days = 1))
                    Key.DirectionRight -> cursor.plus(DatePeriod(days = 1))
                    Key.DirectionUp -> cursor.minus(DatePeriod(days = 7))
                    Key.DirectionDown -> cursor.plus(DatePeriod(days = 7))
                    Key.PageUp -> cursor.minus(DatePeriod(months = 1))
                    Key.PageDown -> cursor.plus(DatePeriod(months = 1))
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) moveTo(target, byKey = true)
                true
            }
        ) {
            calendarWeeks(cursor).forEach { week ->
                Row {
                    week.forEach { date ->
                        if (date.month != cursor.month) {
                            Box(Modifier.size(DayWidth, DayHeight))
                        } else {
                            DayCell(
                                date = date,
                                selected = date == selected,
                                isToday = date == today,
                                enabled = latest == null || date <= latest,
                                isCursor = date == cursor,
                                cursorFocus = cursorFocus,
                                onClick = { onPick(date) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private val DayWidth = 38.dp
private val DayHeight = 32.dp

private fun firstOfMonth(date: LocalDate) = LocalDate(date.year, date.month, 1)

/** Six weeks from Monday on, so that the calendar has the same height in every month. */
internal fun calendarWeeks(date: LocalDate): List<List<LocalDate>> {
    val first = firstOfMonth(date)
    val monday = first.minus(DatePeriod(days = first.dayOfWeek.isoDayNumber - 1))
    return List(42) { monday.plus(DatePeriod(days = it)) }.chunked(7)
}

@Composable
private fun DayCell(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    enabled: Boolean,
    isCursor: Boolean,
    cursorFocus: FocusRequester,
    onClick: () -> Unit
) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(DayWidth, DayHeight)
            .clip(shape)
            .background(if (selected) colors.selected else colors.bgSecondary)
            .then(if (focused) Modifier.border(2.dp, colors.textPrimary, shape) else Modifier)
            .then(if (isCursor) Modifier.focusRequester(cursorFocus) else Modifier)
            .focusProperties { canFocus = isCursor }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = "Pick this day",
                onClick = onClick
            )
            .semantics {
                contentDescription = formatDay(date) + if (isToday) ", today" else ""
                this.selected = selected
            }
    ) {
        Text(
            text = date.day.toString(),
            style = if (isToday) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            color = when {
                selected -> colors.onSelected
                !enabled -> colors.textTertiary.copy(alpha = 0.5f)
                isToday -> colors.accentText
                else -> colors.textPrimary
            },
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
